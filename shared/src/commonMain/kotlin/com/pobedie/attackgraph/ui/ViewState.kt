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

data class MainViewState(
    val stage: Stage = Stage.Import,
    val nodes: List<Node> = emptyList(),
    val edges: List<Edge> = emptyList(),
    val hosts: List<Host> = emptyList(),
    val techniques: List<Technique> = emptyList(),
    val targetGoal: TargetGoal = TargetGoal.HighestSeverity,
    val targetTechniques: List<Pair<String, String>> = emptyList(),
    val rootNodeGoal: RootNodeGoal = RootNodeGoal.Automatic,
    val rootTechniques: List<Pair<String, String>> = emptyList(),
    val isAtlasImported: Boolean = false,
    val isInManualMode: Boolean = false,
    val importedFstekPath: String? = null,
    val importedVulnerabilities: List<FstekAiVulnerability> = emptyList(),
    val softwareCatalog: List<VulnerableSoftware> = emptyList(),
    val tactics: List<Tactic> = emptyList(),
    val currentHostIndex: Int = 0,
    val isFirewallMappingStageAvailable: Boolean = false,
    val firewallRules: List<FirewallRule> = emptyList(),
    val isAttackVectorMappingStageAvailable: Boolean = false,
    val selectedNode: String? = null,
    val selectedEdge: Pair<String, String>? = null, // ids of start and end nodes
    val isPossibleAttackVectorsStageAvailable: Boolean = false,
    val mitigations: List<Mitigation> = emptyList(),
    val isDarkMode: Boolean = false,
    val language: Language = Language.English,
    val consoleText: String = "",
    val isConsoleFrozen: Boolean = false,
) {
    val isSystemConfigurationStageAvailable: Boolean get() = isAtlasImported && importedFstekPath != null
    val isFoundVulnerabilitiesStageAvailable: Boolean get() = isSystemConfigurationStageAvailable
    val isTechniqueSelectionStageAvailable: Boolean get() = isSystemConfigurationStageAvailable

    val selectedTechniquesIds = hosts.flatMap { it.techniquesIds }
}

internal data class WorkflowState(
    val main: MainViewState = MainViewState(),
    val importStage: ImportViewState = ImportViewState(),
    val vulnerabilityMapping: FoundVulnerabilitiesViewState = FoundVulnerabilitiesViewState(),
    val techniqueSelection: TechniqueSelectionViewState = TechniqueSelectionViewState(),
    val neuralNetwork: NeuralNetworkState = NeuralNetworkState(),
)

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
