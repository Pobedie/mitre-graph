package com.pobedie.attackgraph.ui

import com.pobedie.attackgraph.core.entity.Edge
import com.pobedie.attackgraph.core.entity.FirewallRule
import com.pobedie.attackgraph.core.entity.FstekAiVulnerability
import com.pobedie.attackgraph.core.entity.Host
import com.pobedie.attackgraph.core.entity.Mitigation
import com.pobedie.attackgraph.core.entity.Node
import com.pobedie.attackgraph.core.entity.Tactic
import com.pobedie.attackgraph.core.entity.Technique
import com.pobedie.attackgraph.core.entity.VulnerableSoftware
import com.pobedie.attackgraph.core.entity.VulnerabilityTechniqueSuggestion

data class ViewState(
    val stage: Stage = Stage.Import,
    val nodes: List<Node> = emptyList(),
    val edges: List<Edge> = emptyList(),
    val hosts: List<Host> = emptyList(),
    val techniques: List<Technique> = emptyList(),
    val targetGoal: TargetGoal = TargetGoal.HighestSeverity,
    val targetTechniques: List<Pair<String, String>> = emptyList(),
    val rootNodeGoal: RootNodeGoal = RootNodeGoal.Automatic,
    // techniqueId to hostId
    val rootTechniques: List<Pair<String, String>> = emptyList(),

    // Import stage
    val filePath: String = "",
    val fileError: String? = null,
    val isProvidedAtlasDateSelected: Boolean = false,
    val isAtlasImported: Boolean = false,
    val importedFstekPath: String? = null,
    val isFstekImportInProgress: Boolean = false,
    val fstekImportError: String? = null,
    val importedVulnerabilities: List<FstekAiVulnerability> = emptyList(),

    // System configuration stage
    val softwareCatalog: List<VulnerableSoftware> = emptyList(),

    // Found vulnerabilities stage
    val vulnerabilityTechniqueSuggestions: Map<String, List<VulnerabilityTechniqueSuggestion>> = emptyMap(),
    val isVulnerabilityReviewInProgress: Boolean = false,
    val vulnerabilityReviewFailed: Boolean = false,

    // Technique selection stage
    val tactics: List<Tactic> = listOf(),
    val isTargetSelectionInProgress: Boolean = false,
    val isRootSelectionInProgress: Boolean = false,
    val currentHostIndex: Int = 0,

    //Firewall mapping
    val isFirewallMappingStageAvailable: Boolean = false,
    val firewallRules: List<FirewallRule> = emptyList(),

    // Attack vector mapping stage
    val isAttackVectorMappingStageAvailable: Boolean = false,
    val selectedNode: String? = null,
    val selectedEdge: Pair<String, String>? = null, // ids of start and end nodes

    // Possible attack vectors stage
    val isPossibleAttackVectorsStageAvailable: Boolean = false,
    val mitigations: List<Mitigation> = emptyList(),

    // App settings
    val isDarkMode: Boolean = false,
    val language: Language = Language.English,
    val consoleText: String = "",
    val isConsoleFrozen: Boolean = false,

    // DM settings
    val dmUrl: String = "",
    val dmApiKey: String = "",
    val dmModel: String = "",
    val dmConfidenceThreshold: Float = 0.5f,
    val dmTargetBatchSize: Int = 5,
    val availableDmModels: List<String> = emptyList(),
    val isDmModelsLoading: Boolean = false,
    val dmConnectionStatus: DmConnectionStatus = DmConnectionStatus.None,
    val dmRequestError: DmRequestError? = null,
    val isDmAdded: Boolean = false
) {
    val isSystemConfigurationStageAvailable: Boolean get() = isAtlasImported && importedFstekPath != null
    val isFoundVulnerabilitiesStageAvailable: Boolean get() = isSystemConfigurationStageAvailable
    val isTechniqueSelectionStageAvailable: Boolean get() = isSystemConfigurationStageAvailable
    val isVulnerabilityReviewConfigured: Boolean get() = dmUrl.isNotBlank() && dmModel.isNotBlank()

    val selectedTechniquesIds = hosts.flatMap { it.techniquesIds }
}

enum class DmConnectionStatus {
    None,
    Connecting,
    Connected,
    Failed
}

enum class Language(val code: String) {
    English("en"),
    Russian("ru")
}

enum class TargetGoal {
    HighestSeverity,
    Specific
}

enum class RootNodeGoal {
    Automatic,
    Manual
}

enum class Stage {
    Import,
    SystemConfiguration,
    FoundVulnerabilities,
    TechniqueSelection, // User selects techniques from tactics. Similar to MITRE ATLAS site
    FirewallMapping, // User maps allowed routes between hosts
    AttackVectorsBuilding, // User draws edges between nodes and sets risk and penalty values
    EdgeValueCalculation, // Calculates the values of the edges
    PossibleAttackVectors, // Shows nodes that will be mitigated and edges that form a proven attack vector
}

data class DmRequestError(
    val statusCode: Int?,
    val errorCode: String?,
    val message: String
)
