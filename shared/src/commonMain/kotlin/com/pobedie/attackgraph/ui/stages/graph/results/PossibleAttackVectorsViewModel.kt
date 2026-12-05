package com.pobedie.attackgraph.ui.stages.graph.results

import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.no_optimal_path_found
import attackgraph.shared.generated.resources.optimal_path_label
import attackgraph.shared.generated.resources.probable_paths_label
import com.pobedie.attackgraph.core.PathfinderService
import com.pobedie.attackgraph.ui.GraphActions
import com.pobedie.attackgraph.ui.GraphModel
import com.pobedie.attackgraph.ui.MitigationModel
import com.pobedie.attackgraph.ui.Stage
import com.pobedie.attackgraph.ui.WorkflowState
import com.pobedie.attackgraph.ui.formatPath
import com.pobedie.attackgraph.ui.getResolvedTargetTechniques
import com.pobedie.attackgraph.ui.updateMain
import com.pobedie.attackgraph.ui.withCalculatedEdges
import com.pobedie.attackgraph.ui.withResolvedGraphState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

internal class PossibleAttackVectorsViewModel(
    private val scope: CoroutineScope,
    private val pathfinderService: PathfinderService,
    private val state: MutableStateFlow<WorkflowState>,
    private val graph: GraphModel,
    private val mitigations: MitigationModel,
) {
    private var pathConsoleJob: Job? = null

    fun switchToPossibleAttackVectors() {
        pathConsoleJob?.cancel()
        val mainState = state.value.main
        val resolvedTargets = mainState.getResolvedTargetTechniques()
        val currentState = mainState.withResolvedGraphState(resolvedTargets)
        val result = pathfinderService.calculatePaths(
            nodes = currentState.nodes,
            edges = currentState.edges,
            rootTechniques = currentState.rootTechniques,
            targetTechniques = resolvedTargets
        )
        val calculatedEdges = currentState.withCalculatedEdges(result.edges).edges

        state.updateMain {
            it.copy(
                stage = Stage.PossibleAttackVectors,
                rootTechniques = currentState.rootTechniques,
                edges = calculatedEdges,
                consoleText = "",
                isConsoleFrozen = true
            )
        }
        pathConsoleJob = scope.launch {
            val lines = mutableListOf<String>()
            if (result.optimalPaths.isNotEmpty()) {
                lines.add(getString(Res.string.optimal_path_label))
                result.optimalPaths.forEach {
                    lines.add(formatPath(it, currentState.nodes))
                }
                val otherProbablePaths = result.probablePaths.take(4)
                if (otherProbablePaths.isNotEmpty()) {
                    lines.add("\n" + getString(Res.string.probable_paths_label))
                    otherProbablePaths.forEach {
                        lines.add(formatPath(it, currentState.nodes))
                    }
                }
            } else {
                lines.add(getString(Res.string.no_optimal_path_found))
            }
            state.updateMain {
                if (it.stage == Stage.PossibleAttackVectors &&
                    it.edges == calculatedEdges
                ) {
                    it.copy(consoleText = lines.joinToString("\n"), isConsoleFrozen = true)
                } else it
            }
        }
    }

    val actions = GraphActions(
        clearEdgeSelection = graph::clearEdgeSelection,
        clearNodeSelection = graph::clearNodeSelection,
        toggleMitigationRelevance = mitigations::toggleMitigationRelevance,
        deleteEdge = graph::deleteEdge,
        changeEdgeProbability = graph::changeEdgeProbability,
    )
}
