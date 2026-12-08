package com.pobedie.attackgraph.ui

import com.pobedie.attackgraph.core.entity.Edge
import com.pobedie.attackgraph.core.entity.FirewallRule
import com.pobedie.attackgraph.core.entity.Host
import com.pobedie.attackgraph.core.entity.Mitigation
import com.pobedie.attackgraph.core.entity.Node
import com.pobedie.attackgraph.core.entity.Technique
import com.pobedie.attackgraph.core.entity.VulnerableSoftware
import com.pobedie.attackgraph.core.entity.VulnerabilityTechniqueSuggestion

internal data class ImportViewState(
    val filePath: String = "",
    val fileError: String? = null,
    val atlasFetching: Boolean = false,
    val fstekUpdateAvailable: Boolean = false,
    val isAtlasImportInProgress: Boolean = false,
    val isCheckingModelConnections: Boolean = false,
    val needsManualModeConfirmation: Boolean = false,
    val isFstekImportInProgress: Boolean = false,
    val fstekImportError: String? = null,
)

internal data class FoundVulnerabilitiesViewState(
    val vulnerabilityTechniqueSuggestions: Map<String, List<VulnerabilityTechniqueSuggestion>> = emptyMap(),
    val appliedTechniqueIdsByHost: Map<String, Set<String>> = emptyMap(),
    val vulnerabilityKeywords: Map<String, List<String>> = emptyMap(),
    val techniqueKeywords: Map<String, List<String>> = emptyMap(),
    val keywordProgress: MappingProgress? = null,
    val mappingProgress: MappingProgress? = null,
    val isVulnerabilityMappingInProgress: Boolean = false,
    val vulnerabilityMappingFailed: Boolean = false,
)

internal data class MappingProgress(val completed: Long, val total: Long) {
    val fraction: Float get() = completed.toFloat() / total
}

internal data class TechniqueSelectionViewState(
    val isTargetSelectionInProgress: Boolean = false,
    val isRootSelectionInProgress: Boolean = false,
)

internal data class SystemConfigurationViewState(
    val hosts: List<Host>,
    val currentHostIndex: Int,
    val softwareCatalog: List<VulnerableSoftware>,
    val isFoundVulnerabilitiesStageAvailable: Boolean,
)

internal data class FirewallMappingViewState(
    val hosts: List<Host>,
    val techniques: List<Technique>,
    val firewallRules: List<FirewallRule>,
    val selectedNode: String?,
    val selectedEdge: Pair<String, String>?,
)

internal data class GraphDisplayState(
    val nodes: List<Node>,
    val edges: List<Edge>,
    val selectedNode: String?,
    val selectedEdge: Pair<String, String>?,
    val targetTechniques: List<Pair<String, String>>,
    val rootTechniques: List<Pair<String, String>>,
    val mitigations: List<Mitigation>,
)

internal sealed interface GraphViewState {
    val display: GraphDisplayState
    val stage: Stage
}

internal data class GraphBuildingViewState(
    override val display: GraphDisplayState,
    override val stage: Stage,
) : GraphViewState

internal data class PossibleAttackVectorsViewState(
    override val display: GraphDisplayState,
) : GraphViewState {
    override val stage: Stage get() = Stage.PossibleAttackVectors
}

internal fun MainViewState.graphDisplayState() = GraphDisplayState(
    nodes, edges, selectedNode, selectedEdge, targetTechniques, rootTechniques, mitigations,
)

internal data class GraphActions(
    val clearEdgeSelection: () -> Unit,
    val clearNodeSelection: () -> Unit,
    val toggleMitigationRelevance: (String) -> Unit,
    val deleteEdge: (String, String) -> Unit,
    val setNodeConnection: (String) -> Unit = {},
    val selectEdge: (String, String) -> Unit = { _, _ -> },
    val changeEdgeProbability: (String, String, Float) -> Unit,
)
