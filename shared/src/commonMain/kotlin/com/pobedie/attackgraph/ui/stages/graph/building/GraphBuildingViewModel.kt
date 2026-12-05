package com.pobedie.attackgraph.ui.stages.graph.building

import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.dashed_edges_firewall_hint
import attackgraph.shared.generated.resources.target_not_selected_error
import com.pobedie.attackgraph.core.AttackVectorService
import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.calculateProbabilitiesSimple
import com.pobedie.attackgraph.core.entity.Edge
import com.pobedie.attackgraph.core.entity.EdgeState
import com.pobedie.attackgraph.core.isEdgeAllowed
import com.pobedie.attackgraph.ui.GraphActions
import com.pobedie.attackgraph.ui.GraphModel
import com.pobedie.attackgraph.ui.MitigationModel
import com.pobedie.attackgraph.ui.Stage
import com.pobedie.attackgraph.ui.WorkflowState
import com.pobedie.attackgraph.ui.getResolvedTargetTechniques
import com.pobedie.attackgraph.ui.updateMain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

internal class GraphBuildingViewModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val attackVectorService: AttackVectorService,
    private val state: MutableStateFlow<WorkflowState>,
    private val graph: GraphModel,
    private val mitigations: MitigationModel,
    private val clearConsole: () -> Unit,
    private val logToUiConsole: (String) -> Unit,
) {
    fun switchToAttackVectorBuildingStage() {
        clearConsole()
        val currentState = state.value.main

        val nodes = attackVectorService.buildNodes(
            hosts = currentState.hosts,
            tactics = currentState.tactics,
            allTechniques = currentState.techniques
        )

        val resolvedTargets = currentState.getResolvedTargetTechniques()
        val selectedTechniqueIds = currentState.hosts.flatMap { it.techniquesIds }.distinct()

        scope.launch {
            val attackVectors = if (selectedTechniqueIds.isNotEmpty()) {
                mainRepository.getAttackVectors(selectedTechniqueIds)
            } else emptyList()

            val autoEdges = attackVectorService.buildEdgesFromCaseStudies(
                nodes = nodes,
                attackVectors = attackVectors,
                mitigations = currentState.mitigations,
                firewallRules = currentState.firewallRules
            )

            val validExistingEdges = currentState.edges.filter { edge ->
                nodes.any { it.id == edge.startNode } && nodes.any { it.id == edge.endNode }
            }

            val allEdges = (validExistingEdges + autoEdges).distinctBy { it.startNode to it.endNode }
            val calculatedEdges = calculateProbabilitiesSimple(allEdges, nodes)

            state.updateMain {
                it.copy(
                    stage = Stage.AttackVectorsBuilding,
                    nodes = nodes,
                    edges = calculatedEdges,
                    selectedNode = null,
                    targetTechniques = resolvedTargets
                )
            }

            if (resolvedTargets.isEmpty()) {
                logToUiConsole(getString(Res.string.target_not_selected_error))
            }
            if (calculatedEdges.any { it.state == EdgeState.Blocked }) {
                logToUiConsole(getString(Res.string.dashed_edges_firewall_hint))
            }
        }
    }

    fun setNodeConnection(selectedNode: String) {
        state.updateMain { state ->
            if (state.selectedNode == null) {
                state.copy(
                    selectedNode = selectedNode
                )
            } else if (
                selectedNode == state.selectedNode ||
                state.edges.find { edge ->
                    (edge.startNode == state.selectedNode && edge.endNode == selectedNode)
                } != null
            ) {
                state.copy(
                    selectedNode = null
                )
            } else {
                val newEdges = state.edges.toMutableList()
                val edge =
                    Edge(
                        startNode = state.selectedNode,
                        endNode = selectedNode,
                        )
                val edgeState = if (isEdgeAllowed(edge, state.firewallRules, state.nodes)) {
                    EdgeState.Idle
                } else {
                    EdgeState.Blocked
                }
                newEdges.add(
                    edge.copy(state = edgeState)
                )
                val updatedEdges = calculateProbabilitiesSimple(newEdges, state.nodes)
                state.copy(
                    edges = updatedEdges,
                    selectedNode = null
                )
            }
        }
    }

    val actions = GraphActions(
        clearEdgeSelection = graph::clearEdgeSelection,
        clearNodeSelection = graph::clearNodeSelection,
        setNodeConnection = ::setNodeConnection,
        toggleMitigationRelevance = mitigations::toggleMitigationRelevance,
        deleteEdge = graph::deleteEdge,
        selectEdge = graph::selectEdge,
        changeEdgeProbability = graph::changeEdgeProbability,
    )
}
