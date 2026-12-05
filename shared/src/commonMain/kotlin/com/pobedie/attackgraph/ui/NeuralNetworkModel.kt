package com.pobedie.attackgraph.ui

import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.entity.FstekAiVulnerability
import com.pobedie.attackgraph.core.entity.Technique
import com.pobedie.attackgraph.core.entity.UserSettings
import com.pobedie.attackgraph.network.DmRequestException
import com.pobedie.attackgraph.network.DmService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class NeuralNetworkModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val dmService: DmService,
    private val state: MutableStateFlow<WorkflowState>,
) {
    fun withSavedSettings(current: NeuralNetworkState, saved: UserSettings?): NeuralNetworkState =
        current.copy(
            dmUrl = saved?.dmUrl ?: "",
            dmApiKey = saved?.dmApiKey ?: "",
            dmModel = saved?.dmModel ?: "",
            dmConfidenceThreshold = saved?.dmConfidenceThreshold ?: 0.5f,
            dmTargetBatchSize = saved?.dmTargetBatchSize ?: 5,
            isDmAdded = saved != null,
        )

    private fun updateState(transform: (NeuralNetworkState) -> NeuralNetworkState) {
        state.update { it.copy(neuralNetwork = transform(it.neuralNetwork)) }
    }

    suspend fun mapVulnerabilityToTechniques(
        endpoint: String,
        settings: NeuralNetworkState,
        vulnerabilities: List<FstekAiVulnerability>,
        techniques: List<Technique>,
    ) = dmService.mapVulnerabilityToTechniques(
        endpoint = endpoint,
        apiKey = settings.dmApiKey,
        model = settings.dmModel,
        fstekRecords = vulnerabilities,
        mitreTechniques = techniques,
        batchSize = settings.dmTargetBatchSize,
        onError = ::awaitDmRetry,
    )

    fun updateDmUrl(url: String) {
        updateState { it.copy(dmUrl = url, dmConnectionStatus = DmConnectionStatus.None) }
    }

    fun updateDmApiKey(key: String) {
        updateState { it.copy(dmApiKey = key, dmConnectionStatus = DmConnectionStatus.None) }
    }

    fun updateDmModel(model: String) {
        updateState { it.copy(dmModel = model, dmConnectionStatus = DmConnectionStatus.None) }
    }

    fun updateDmConfidenceThreshold(threshold: Float) {
        require(threshold.isFinite() && threshold in 0f..1f)
        updateState { it.copy(dmConfidenceThreshold = threshold) }
    }

    fun updateDmTargetBatchSize(size: Int) {
        updateState { it.copy(dmTargetBatchSize = size) }
    }

    fun saveDmSettings() {
        val current = state.value.neuralNetwork
        mainRepository.saveUserSettings(UserSettings(
            dmUrl = current.dmUrl,
            dmApiKey = current.dmApiKey,
            dmModel = current.dmModel,
            dmConfidenceThreshold = current.dmConfidenceThreshold,
            dmTargetBatchSize = current.dmTargetBatchSize
        ))
    }

    private val dmErrorMutex = Mutex()
    private var pendingDmRetry: CompletableDeferred<Boolean>? = null

    private suspend fun awaitDmRetry(error: DmRequestException): Boolean = dmErrorMutex.withLock {
        val decision = CompletableDeferred<Boolean>()
        pendingDmRetry = decision
        updateState {
            it.copy(dmRequestError = DmRequestError(error.statusCode, error.errorCode, error.message))
        }
        try {
            decision.await()
        } finally {
            pendingDmRetry = null
            updateState { it.copy(dmRequestError = null) }
        }
    }

    fun retryDmRequest() {
        pendingDmRetry?.complete(true)
    }

    fun dismissDmRequestError() {
        pendingDmRetry?.complete(false)
    }

    fun fetchDmModels() {
        val currentState = state.value.neuralNetwork
        if (currentState.dmUrl.isBlank()) return

        updateState { it.copy(isDmModelsLoading = true) }

        scope.launch {
            try {
                val models = dmService.fetchModels(currentState.dmUrl, currentState.dmApiKey, ::awaitDmRetry)
                updateState {
                    it.copy(
                        availableDmModels = models,
                        isDmModelsLoading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                updateState { it.copy(isDmModelsLoading = false) }
            }
        }
    }

    fun checkDmConnection() {
        val currentState = state.value.neuralNetwork
        if (currentState.dmModel.isBlank() || currentState.dmConnectionStatus == DmConnectionStatus.Connecting) return
        val settings = UserSettings(
            dmUrl = currentState.dmUrl,
            dmApiKey = currentState.dmApiKey,
            dmModel = currentState.dmModel,
            dmConfidenceThreshold = currentState.dmConfidenceThreshold,
            dmTargetBatchSize = currentState.dmTargetBatchSize
        )

        updateState { it.copy(dmConnectionStatus = DmConnectionStatus.Connecting) }

        scope.launch {
            try {
                val models = dmService.fetchModels(settings.dmUrl, settings.dmApiKey, ::awaitDmRetry)
                if (state.value.neuralNetwork.dmUrl != settings.dmUrl || state.value.neuralNetwork.dmApiKey != settings.dmApiKey ||
                    state.value.neuralNetwork.dmModel != settings.dmModel) return@launch
                saveDmSettings()

                updateState {
                    it.copy(
                        dmConnectionStatus = DmConnectionStatus.Connected,
                        availableDmModels = models,
                        isDmAdded = true
                    )
                }
            } catch (e: CancellationException) {
                updateState {
                    if (it.dmConnectionStatus == DmConnectionStatus.Connecting) {
                        it.copy(dmConnectionStatus = DmConnectionStatus.None)
                    } else it
                }
                throw e
            } catch (e: Exception) {
                updateState {
                    if (it.dmUrl == settings.dmUrl && it.dmApiKey == settings.dmApiKey && it.dmModel == settings.dmModel) {
                        it.copy(dmConnectionStatus = DmConnectionStatus.Failed)
                    } else it
                }
                e.printStackTrace()
            }
        }
    }
}

internal data class NeuralNetworkState(
    val dmUrl: String = "",
    val dmApiKey: String = "",
    val dmModel: String = "",
    val dmConfidenceThreshold: Float = 0.5f,
    val dmTargetBatchSize: Int = 5,
    val availableDmModels: List<String> = emptyList(),
    val isDmModelsLoading: Boolean = false,
    val dmConnectionStatus: DmConnectionStatus = DmConnectionStatus.None,
    val dmRequestError: DmRequestError? = null,
    val isDmAdded: Boolean = false,
) {
    val isVulnerabilityReviewConfigured: Boolean get() = dmUrl.isNotBlank() && dmModel.isNotBlank()
}

enum class DmConnectionStatus {
    None,
    Connecting,
    Connected,
    Failed
}

data class DmRequestError(
    val statusCode: Int?,
    val errorCode: String?,
    val message: String
)
