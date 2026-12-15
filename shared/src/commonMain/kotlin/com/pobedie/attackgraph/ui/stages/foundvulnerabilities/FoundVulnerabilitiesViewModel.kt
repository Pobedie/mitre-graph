package com.pobedie.attackgraph.ui.stages.foundvulnerabilities

import com.pobedie.attackgraph.core.KeywordCache
import com.pobedie.attackgraph.core.KeywordCache.RecordKind
import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.entity.indexSoftwareVulnerabilities
import com.pobedie.attackgraph.core.entity.productKey
import com.pobedie.attackgraph.core.entity.variantKey
import com.pobedie.attackgraph.network.LlmService
import com.pobedie.attackgraph.network.decisionApiEndpoint
import com.pobedie.attackgraph.network.keywordSource
import com.pobedie.attackgraph.ui.FoundVulnerabilitiesViewState
import com.pobedie.attackgraph.ui.KeywordCacheResetStatus
import com.pobedie.attackgraph.ui.NeuralNetworkModel
import com.pobedie.attackgraph.ui.MappingProgress
import com.pobedie.attackgraph.ui.Stage
import com.pobedie.attackgraph.ui.WorkflowState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class FoundVulnerabilitiesViewModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val neuralNetwork: NeuralNetworkModel,
    private val llmService: LlmService,
    private val state: MutableStateFlow<WorkflowState>,
) {
    private val keywordCache = KeywordCache(mainRepository.settingsDatabase)
    private var vulnerabilityMappingJob: Job? = null

    fun mapVulnerabilitiesToTechniques(dmEndpoint: String, llmEndpoint: String) {
        val snapshot = state.value
        val current = snapshot.main
        val settings = snapshot.neuralNetwork
        if (snapshot.vulnerabilityMapping.isVulnerabilityMappingInProgress || !settings.isVulnerabilityMappingConfigured ||
            current.isInManualMode || current.stage != Stage.FoundVulnerabilities ||
            dmEndpoint != decisionApiEndpoint(settings.dmUrl, "systemone") ||
            llmEndpoint != decisionApiEndpoint(settings.llmUrl, "chat/completions")
        ) return

        updateMappingState { FoundVulnerabilitiesViewState(isVulnerabilityMappingInProgress = true) }
        vulnerabilityMappingJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val vulnerabilities = withContext(Dispatchers.Default) {
                    val index = indexSoftwareVulnerabilities(current.importedVulnerabilities)
                    current.hosts.flatMap { host ->
                        host.software.flatMap { software ->
                            index[software.productKey() to software.variantKey()].orEmpty()
                        }
                    }.distinctBy { it.identifier }
                }
                val (atlasTechniques, _) = mainRepository.getTacticsWithTechniques()
                val techniques = atlasTechniques.distinctBy { it.id }
                if (vulnerabilities.isEmpty() || techniques.isEmpty()) return@launch

                val totalKeywordRecords = vulnerabilities.size.toLong() + techniques.size
                var completedKeywordRecords = 0L
                updateMappingState { it.copy(keywordProgress = MappingProgress(completedKeywordRecords, totalKeywordRecords)) }

                val llmModel = settings.llmSettings.model
                val vulnerabilityKeywords = vulnerabilities.associate { vulnerability ->
                    val keywords = keywordCache.getOrGenerate(
                        RecordKind.Vulnerability, vulnerability.identifier, vulnerability.keywordSource(), llmModel,
                    ) {
                        llmService.extractVulnerabilityKeywords(llmEndpoint, settings.llmApiKey, llmModel, vulnerability)
                    }
                    completedKeywordRecords++
                    updateMappingState { it.copy(keywordProgress = MappingProgress(completedKeywordRecords, totalKeywordRecords)) }
                    vulnerability.identifier to keywords
                }
                updateMappingState { it.copy(vulnerabilityKeywords = vulnerabilityKeywords) }

                val techniqueKeywords = techniques.associate { technique ->
                    val keywords = keywordCache.getOrGenerate(
                        RecordKind.Technique, technique.id, technique.keywordSource(), llmModel,
                    ) {
                        llmService.extractTechniqueKeywords(llmEndpoint, settings.llmApiKey, llmModel, technique)
                    }
                    completedKeywordRecords++
                    updateMappingState { it.copy(keywordProgress = MappingProgress(completedKeywordRecords, totalKeywordRecords)) }
                    technique.id to keywords
                }
                updateMappingState { it.copy(techniqueKeywords = techniqueKeywords) }

                val suggestions = neuralNetwork.mapVulnerabilityToTechniques(
                    dmEndpoint, settings, vulnerabilityKeywords, techniques, techniqueKeywords,
                ) { completed, total ->
                    updateMappingState { it.copy(mappingProgress = MappingProgress(completed, total)) }
                }
                ensureActive()
                updateMappingState { it.copy(vulnerabilityTechniqueSuggestions = suggestions) }
            } catch (e: CancellationException) {
                println("ERROR Exception during vulnerabilities to techniques mapping :  ${e}")
                throw e
            } catch (e: Exception) {
                println("ERROR Exception during vulnerabilities to techniques mapping :  ${e}")
                updateMappingState { it.copy(vulnerabilityMappingFailed = true) }
            } finally {
                updateMappingState { it.copy(isVulnerabilityMappingInProgress = false) }
            }
        }
    }

    fun cancelMapping() {
        vulnerabilityMappingJob?.cancel()
    }

    suspend fun clearKeywordCache() = keywordCache.clear()

    suspend fun clear() {
        vulnerabilityMappingJob?.cancelAndJoin()
        updateMappingState { FoundVulnerabilitiesViewState() }
    }

    private fun updateMappingState(transform: (FoundVulnerabilitiesViewState) -> FoundVulnerabilitiesViewState) {
        state.update { it.copy(vulnerabilityMapping = transform(it.vulnerabilityMapping)) }
    }
}
