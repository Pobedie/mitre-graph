package com.pobedie.attackgraph.ui

import com.pobedie.attackgraph.core.entity.Edge
import com.pobedie.attackgraph.core.entity.FirewallRule
import com.pobedie.attackgraph.core.entity.FstekAiVulnerability
import com.pobedie.attackgraph.core.entity.Host
import com.pobedie.attackgraph.core.entity.Mitigation
import com.pobedie.attackgraph.core.entity.Node
import com.pobedie.attackgraph.core.entity.Technique
import com.pobedie.attackgraph.core.entity.VulnerableSoftware
import com.pobedie.attackgraph.core.entity.VulnerabilityTechniqueSuggestion
import com.pobedie.attackgraph.core.entity.indexSoftwareVulnerabilities
import com.pobedie.attackgraph.core.entity.productKey
import com.pobedie.attackgraph.core.entity.variantKey
import java.time.LocalDate

internal data class ImportViewState(
    val localMode: Boolean = false,
    val automaticFstek: FstekData? = null,
    val localAtlasPath: String = "",
    val localFstekPath: String = "",
    val localError: String? = null,
    val filePath: String = "",
    val fileError: String? = null,
    val atlasFetching: Boolean = false,
    val atlasUpdateAvailable: Boolean = false,
    val fstekUpdateAvailable: Boolean = false,
    val isAtlasImportInProgress: Boolean = false,
    val isCheckingModelConnections: Boolean = false,
    val needsManualModeConfirmation: Boolean = false,
    val isFstekImportInProgress: Boolean = false,
    val fstekImportError: String? = null,
    val fstekLastUpdated: LocalDate? = null,
    val keywordCacheResetStatus: KeywordCacheResetStatus = KeywordCacheResetStatus.Idle,
) {
    val canImport: Boolean
        get() = !isAtlasImportInProgress && if (localMode) {
            localAtlasPath.isNotBlank() && localFstekPath.isNotBlank()
        } else {
            filePath.isNotBlank() && !atlasFetching
        }
}


internal data class FstekData(
    val path: String,
    val vulnerabilities: List<FstekAiVulnerability>,
    val catalog: List<VulnerableSoftware> = vulnerabilities.flatMap { it.software }.distinct(),
)

internal enum class KeywordCacheResetStatus {
    Idle,
    Resetting,
    Cleared,
    Failed,
}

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
    val mappedSoftwareByNodeId: Map<String, List<GraphVulnerabilitySoftware>>,
)

internal data class GraphVulnerabilitySoftware(
    val vulnerability: FstekAiVulnerability,
    val software: VulnerableSoftware,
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

internal fun MainViewState.graphDisplayState(
    mappedSoftwareByNodeId: Map<String, List<GraphVulnerabilitySoftware>>,
) = GraphDisplayState(
    nodes, edges, selectedNode, selectedEdge, targetTechniques, rootTechniques, mitigations, mappedSoftwareByNodeId,
)

internal fun mappedGraphSoftware(
    nodes: List<Node>,
    hosts: List<Host>,
    vulnerabilities: List<FstekAiVulnerability>,
    suggestions: Map<String, List<VulnerabilityTechniqueSuggestion>>,
    confidenceThreshold: Float,
): Map<String, List<GraphVulnerabilitySoftware>> {
    if (nodes.isEmpty() || suggestions.isEmpty()) return emptyMap()

    val vulnerabilityIndex = indexSoftwareVulnerabilities(vulnerabilities)
    val nodesByHost = nodes.groupBy { it.hostId }
    val matchesByNode = mutableMapOf<String, MutableList<GraphVulnerabilitySoftware>>()

    for (host in hosts) {
        val nodesByTechnique = nodesByHost[host.id]?.associateBy { it.techniqueId } ?: continue
        for (software in host.software.distinctBy { it.productKey() to it.variantKey() }) {
            val matches = vulnerabilityIndex[software.productKey() to software.variantKey()].orEmpty()
            for (vulnerability in matches) {
                val matchingTechniqueIds = suggestions[vulnerability.identifier].orEmpty()
                    .filter { it.confidence > confidenceThreshold }
                    .map { it.techniqueId }
                    .distinct()
                for (techniqueId in matchingTechniqueIds) {
                    val node = nodesByTechnique[techniqueId] ?: continue
                    matchesByNode.getOrPut(node.id) { mutableListOf() }
                        .add(GraphVulnerabilitySoftware(vulnerability, software))
                }
            }
        }
    }

    return matchesByNode
}

internal data class GraphActions(
    val clearEdgeSelection: () -> Unit,
    val clearNodeSelection: () -> Unit,
    val toggleMitigationRelevance: (String) -> Unit,
    val deleteEdge: (String, String) -> Unit,
    val setNodeConnection: (String) -> Unit = {},
    val selectEdge: (String, String) -> Unit = { _, _ -> },
    val changeEdgeProbability: (String, String, Float) -> Unit,
)
