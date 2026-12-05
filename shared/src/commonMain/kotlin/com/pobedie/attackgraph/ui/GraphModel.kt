package com.pobedie.attackgraph.ui

import com.pobedie.attackgraph.core.entity.Edge
import com.pobedie.attackgraph.core.entity.EdgeState
import kotlinx.coroutines.flow.MutableStateFlow

internal class GraphModel(private val state: MutableStateFlow<WorkflowState>) {
    fun selectEdge(startNode: String, endNode: String) {
        state.updateMain {
            it.copy(
                selectedEdge = Pair(startNode, endNode)
            )
        }
    }

    fun clearEdgeSelection() {
        state.updateMain {
            it.copy(
                selectedEdge = null
            )
        }
    }

    fun clearNodeSelection() {
        state.updateMain {
            it.copy(
                selectedNode = null
            )
        }
    }

    fun selectSourceNode(id: String) {
        state.updateMain { it.copy(selectedNode = id) }
    }

    fun deleteEdge(startNode: String, endNode: String) {
        state.updateMain {
            val newEdges = it.edges.mapNotNull {
                if (it.startNode == startNode && it.endNode == endNode) null else it
            }
            it.copy(edges = newEdges)
        }
    }

    fun changeEdgeProbability(startNode: String, endNode: String, value: Float) {
        state.updateMain {
            val newEdges = it.edges.map {
                if (it.startNode == startNode && it.endNode == endNode) {
                    it.copy(
                        probability = value
                    )
                } else it
            }
            it.copy(edges = newEdges)
        }
    }
}

internal fun MainViewState.withResolvedGraphState(resolvedTargets: List<Pair<String, String>>): MainViewState {
    val roots = if (rootNodeGoal == RootNodeGoal.Automatic) {
        val incomingNodes = edges.mapTo(mutableSetOf()) { it.endNode }
        val outgoingNodes = edges.mapTo(mutableSetOf()) { it.startNode }
        nodes.filter { it.id !in incomingNodes && it.id in outgoingNodes }
            .map { it.techniqueId to it.hostId }
    } else rootTechniques

    return copy(
        rootTechniques = roots,
        selectedEdge = selectedEdge?.takeIf { selected ->
            edges.any { it.startNode == selected.first && it.endNode == selected.second }
        },
        isPossibleAttackVectorsStageAvailable = edges.size >= 3 &&
                edges.none { it.probability == null } &&
                edges.any { edge ->
                    resolvedTargets.any { target -> edge.endNode == "${target.second}_${target.first}" }
                },
        isAttackVectorMappingStageAvailable = resolvedTargets.isNotEmpty(),
        isFirewallMappingStageAvailable = hosts.count { it.techniquesIds.isNotEmpty() } >= 2
    )
}

internal fun MainViewState.withCalculatedEdges(calculatedEdges: List<Edge>): MainViewState {
    val calculatedByEndpoints = calculatedEdges.associateBy { it.startNode to it.endNode }
    return copy(edges = edges.map { edge ->
        calculatedByEndpoints[edge.startNode to edge.endNode] ?: when (edge.state) {
            EdgeState.MostOptimal, EdgeState.Probable -> edge.copy(state = EdgeState.Idle)
            else -> edge
        }
    })
}

internal fun MainViewState.getResolvedTargetTechniques(): List<Pair<String, String>> {
    return when (targetGoal) {
        TargetGoal.Specific -> targetTechniques
        TargetGoal.HighestSeverity -> {
            val allTechniquesWithHost = hosts.flatMap { host ->
                host.techniquesIds.mapNotNull { techId ->
                    val tech = techniques.find { it.id == techId } ?: return@mapNotNull null
                    tech to host.id
                }
            }
            if (allTechniquesWithHost.isEmpty()) return emptyList()

            val maxPos = allTechniquesWithHost.maxOfOrNull { (tech, _) ->
                tactics.find { it.id == tech.tacticId }?.position ?: 0
            } ?: 0

            val techsInMaxTactic = allTechniquesWithHost.filter { (tech, _) ->
                (tactics.find { it.id == tech.tacticId }?.position ?: 0) == maxPos
            }

            val maxSeverity = techsInMaxTactic.maxOfOrNull { it.first.severityScore } ?: 0

            techsInMaxTactic.filter { it.first.severityScore == maxSeverity }
                .map { it.first.id to it.second }
                .distinct()
        }
    }
}
