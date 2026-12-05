package com.pobedie.attackgraph.ui.stages.techniqueselection

import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.entity.indexSoftwareVulnerabilities
import com.pobedie.attackgraph.core.entity.productKey
import com.pobedie.attackgraph.core.entity.variantKey
import com.pobedie.attackgraph.ui.MainViewState
import com.pobedie.attackgraph.ui.MitigationModel
import com.pobedie.attackgraph.ui.RootNodeGoal
import com.pobedie.attackgraph.ui.Stage
import com.pobedie.attackgraph.ui.TargetGoal
import com.pobedie.attackgraph.ui.TechniqueSelectionViewState
import com.pobedie.attackgraph.ui.WorkflowState
import com.pobedie.attackgraph.ui.updateMain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class TechniqueSelectionViewModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val state: MutableStateFlow<WorkflowState>,
    private val mitigations: MitigationModel,
    private val clearConsole: () -> Unit,
) {
    fun switchToTechniqueSelectionStage() {
        if (!state.value.main.isTechniqueSelectionStageAvailable) return
        clearConsole()
        scope.launch {
            val (techniques, tactics) = mainRepository.getTacticsWithTechniques()
            state.update { snapshot ->
                val next = snapshot.applyMappedTechniques(techniques.map { it.id }.toSet())
                next.copy(main = next.main.copy(
                    stage = Stage.TechniqueSelection,
                    techniques = techniques,
                    tactics = tactics,
                ))
            }
            mitigations.fetchMitigations()
        }
    }

    private fun WorkflowState.applyMappedTechniques(availableTechniqueIds: Set<String>): WorkflowState {
        val suggestions = vulnerabilityMapping.vulnerabilityTechniqueSuggestions
        if (main.isInManualMode || suggestions.isEmpty()) return this

        val threshold = neuralNetwork.dmConfidenceThreshold
        val vulnerabilityIndex = indexSoftwareVulnerabilities(main.importedVulnerabilities)
        val appliedByHost = vulnerabilityMapping.appliedTechniqueIdsByHost.toMutableMap()
        val updatedHosts = main.hosts.map { host ->
            val mappedIds = host.software.asSequence()
                .flatMap { vulnerabilityIndex[it.productKey() to it.variantKey()].orEmpty() }
                .distinctBy { it.identifier }
                .flatMap { suggestions[it.identifier].orEmpty() }
                .filter { it.confidence > threshold && it.techniqueId in availableTechniqueIds }
                .map { it.techniqueId }
                .toSet()
            val previouslyApplied = appliedByHost[host.id].orEmpty()
            val newIds = mappedIds - previouslyApplied
            if (newIds.isEmpty()) {
                host
            } else {
                // Remember preselected IDs so revisiting the stage respects manual deselection.
                appliedByHost[host.id] = previouslyApplied + newIds
                host.copy(techniquesIds = (host.techniquesIds + newIds).distinct())
            }
        }
        return copy(
            main = main.copy(hosts = updatedHosts),
            vulnerabilityMapping = vulnerabilityMapping.copy(appliedTechniqueIdsByHost = appliedByHost),
        )
    }

    fun setTargetGoal(goal: TargetGoal) {
        state.update { snapshot ->
            val main = snapshot.main
            val selection = snapshot.techniqueSelection
            val wasAlreadySpecific = main.targetGoal == TargetGoal.Specific && goal == TargetGoal.Specific
            snapshot.copy(
                main = main.copy(
                    targetGoal = goal,
                    targetTechniques = if (main.targetGoal != goal) emptyList() else main.targetTechniques,
                ),
                techniqueSelection = selection.copy(
                    isTargetSelectionInProgress = if (wasAlreadySpecific) {
                        !selection.isTargetSelectionInProgress
                    } else {
                        goal == TargetGoal.Specific
                    },
                    isRootSelectionInProgress = false,
                ),
            )
        }
    }

    fun selectTargetTechnique(techniqueId: String) {
        state.update { snapshot ->
            val main = snapshot.main
            val hostId = main.hosts[main.currentHostIndex].id
            val targetPair = techniqueId to hostId
            val updatedMain = if (targetPair in main.targetTechniques) {
                main.copy(targetTechniques = main.targetTechniques - targetPair)
            } else {
                main.copy(targetTechniques = main.targetTechniques + targetPair)
                    .addTechniqueIfMissing(hostId, techniqueId)
            }
            snapshot.copy(
                main = updatedMain,
                techniqueSelection = snapshot.techniqueSelection.copy(isTargetSelectionInProgress = true),
            )
        }
    }

    fun setRootNodeGoal(goal: RootNodeGoal) {
        state.update { snapshot ->
            val main = snapshot.main
            val selection = snapshot.techniqueSelection
            val wasAlreadyManual = main.rootNodeGoal == RootNodeGoal.Manual && goal == RootNodeGoal.Manual
            snapshot.copy(
                main = main.copy(
                    rootNodeGoal = goal,
                    rootTechniques = if (main.rootNodeGoal != goal) emptyList() else main.rootTechniques,
                ),
                techniqueSelection = selection.copy(
                    isRootSelectionInProgress = if (wasAlreadyManual) {
                        !selection.isRootSelectionInProgress
                    } else {
                        goal == RootNodeGoal.Manual
                    },
                    isTargetSelectionInProgress = false,
                ),
            )
        }
    }

    fun selectRootTechnique(techniqueId: String) {
        state.update { snapshot ->
            val main = snapshot.main
            val hostId = main.hosts[main.currentHostIndex].id
            val rootPair = techniqueId to hostId
            val updatedMain = if (rootPair in main.rootTechniques) {
                main.copy(rootTechniques = main.rootTechniques - rootPair)
            } else {
                main.copy(rootTechniques = main.rootTechniques + rootPair)
                    .addTechniqueIfMissing(hostId, techniqueId)
            }
            snapshot.copy(
                main = updatedMain,
                techniqueSelection = snapshot.techniqueSelection.copy(isRootSelectionInProgress = true),
            )
        }
    }

    private fun MainViewState.addTechniqueIfMissing(hostId: String, techniqueId: String): MainViewState {
        if (selectedTechniquesIds.contains(techniqueId)) return this
        return this.copy(
            hosts = hosts.map { host ->
                if (host.id == hostId) {
                    host.copy(
                        techniquesIds = host.techniquesIds + techniqueId
                    )
                } else host
            }
        )
    }

    fun cancelSelectionMode() {
        state.update { it.copy(techniqueSelection = TechniqueSelectionViewState()) }
    }

    fun toggleTechnique(selectedTechniqueId: String) {
        state.updateMain { state ->
            val isTechniqueAlreadySelected = state.hosts[state.currentHostIndex].techniquesIds.contains(selectedTechniqueId)

            state.copy(
                hosts = state.hosts.mapIndexed { index, host ->
                    if (index == state.currentHostIndex) {
                        if (isTechniqueAlreadySelected) {
                            host.copy(
                                techniquesIds = host.techniquesIds.filter { it != selectedTechniqueId }
                            )
                        } else {
                            host.copy(
                                techniquesIds = host.techniquesIds + selectedTechniqueId
                            )
                        }
                    } else host
                },
            ).let { newState ->
                if (isTechniqueAlreadySelected) {
                    val currentHostId = newState.hosts[newState.currentHostIndex].id
                    newState.copy(
                        rootTechniques = newState.rootTechniques.filter { it != (selectedTechniqueId to currentHostId) },
                        targetTechniques = newState.targetTechniques.filter { it != (selectedTechniqueId to currentHostId) }
                    )
                } else newState
            }
        }
    }

    fun updateTechniqueSeverityScore(hostId: String, techniqueId: String, score: Int) {
        state.updateMain { state ->
            val newTechniques = state.techniques.map { tech ->
                if (tech.id == techniqueId) tech.copy(severityScore = score) else tech
            }
            state.copy(techniques = newTechniques)
        }
    }

    fun removeTechniqueFromHost(hostId: String, techniqueId: String) {
        state.updateMain { state ->
            val newHosts = state.hosts.map { host ->
                if (host.id == hostId) {
                    val newTechniquesIds = host.techniquesIds.filter { it != techniqueId }
                    host.copy(techniquesIds = newTechniquesIds)
                } else host
            }

            state.copy(
                hosts = newHosts,
                rootTechniques = state.rootTechniques.filter { it != (techniqueId to hostId) },
                targetTechniques = state.targetTechniques.filter { it != (techniqueId to hostId) }
            )
        }
    }

    fun clearTechniqueSelections() {
        state.update { snapshot ->
            val main = snapshot.main
            snapshot.copy(
                main = main.copy(
                    hosts = main.hosts.map { it.copy(techniquesIds = emptyList()) },
                    targetTechniques = emptyList(),
                    rootTechniques = emptyList(),
                    targetGoal = TargetGoal.HighestSeverity,
                    isAttackVectorMappingStageAvailable = false,
                    mitigations = emptyList(),
                ),
                techniqueSelection = snapshot.techniqueSelection.copy(isTargetSelectionInProgress = false),
            )
        }
    }

    fun toggleMitigationRelevance(id: String) = mitigations.toggleMitigationRelevance(id)
}
