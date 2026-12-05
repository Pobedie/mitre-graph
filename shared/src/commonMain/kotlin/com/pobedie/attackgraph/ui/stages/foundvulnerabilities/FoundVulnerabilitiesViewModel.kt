package com.pobedie.attackgraph.ui.stages.foundvulnerabilities

import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.entity.indexSoftwareVulnerabilities
import com.pobedie.attackgraph.core.entity.productKey
import com.pobedie.attackgraph.core.entity.variantKey
import com.pobedie.attackgraph.network.decisionApiEndpoint
import com.pobedie.attackgraph.ui.FoundVulnerabilitiesViewState
import com.pobedie.attackgraph.ui.NeuralNetworkModel
import com.pobedie.attackgraph.ui.Stage
import com.pobedie.attackgraph.ui.WorkflowState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class FoundVulnerabilitiesViewModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val neuralNetwork: NeuralNetworkModel,
    private val state: MutableStateFlow<WorkflowState>,
) {
    private var vulnerabilityReviewJob: Job? = null

    fun mapVulnerabilitiesToTechniques(endpoint: String) {
        val snapshot = state.value
        val current = snapshot.main
        val settings = snapshot.neuralNetwork
        if (snapshot.review.isVulnerabilityReviewInProgress || !settings.isVulnerabilityReviewConfigured ||
            current.isInManualMode || current.stage != Stage.FoundVulnerabilities ||
            endpoint != decisionApiEndpoint(settings.dmUrl, "systemone")
        ) return

        updateReview { it.copy(isVulnerabilityReviewInProgress = true, vulnerabilityReviewFailed = false) }
        vulnerabilityReviewJob = scope.launch {
            try {
                val vulnerabilities = withContext(Dispatchers.Default) {
                    val index = indexSoftwareVulnerabilities(current.importedVulnerabilities)
                    current.hosts.flatMap { host ->
                        host.software.flatMap { software ->
                            index[software.productKey() to software.variantKey()].orEmpty()
                        }
                    }.distinctBy { it.identifier }
                }
                val (techniques, _) = mainRepository.getTacticsWithTechniques()
                if (vulnerabilities.isEmpty() || techniques.isEmpty()) return@launch

                val suggestions = neuralNetwork.mapVulnerabilityToTechniques(endpoint, settings, vulnerabilities, techniques)
                updateReview { it.copy(vulnerabilityTechniqueSuggestions = suggestions) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                updateReview { it.copy(vulnerabilityReviewFailed = true) }
            } finally {
                updateReview { it.copy(isVulnerabilityReviewInProgress = false) }
            }
        }
    }

    suspend fun clear() {
        vulnerabilityReviewJob?.cancelAndJoin()
        updateReview {
            it.copy(vulnerabilityTechniqueSuggestions = emptyMap(), vulnerabilityReviewFailed = false)
        }
    }

    private fun updateReview(transform: (FoundVulnerabilitiesViewState) -> FoundVulnerabilitiesViewState) {
        state.update { it.copy(review = transform(it.review)) }
    }
}
