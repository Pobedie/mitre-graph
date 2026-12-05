package com.pobedie.attackgraph.ui

import com.pobedie.attackgraph.core.LlmSettingsStore
import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.entity.DEFAULT_DM_CONFIDENCE_THRESHOLD
import com.pobedie.attackgraph.core.entity.LlmSettings
import com.pobedie.attackgraph.core.entity.Technique
import com.pobedie.attackgraph.core.entity.UserSettings
import com.pobedie.attackgraph.network.DmRequestException
import com.pobedie.attackgraph.network.DmService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

internal class NeuralNetworkModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val dmService: DmService,
    private val state: MutableStateFlow<WorkflowState>,
    private val llmSettingsStore: LlmSettingsStore,
) {
    fun withSavedSettings(current: NeuralNetworkState, saved: UserSettings?): NeuralNetworkState =
        current.copy(
            dmUrl = saved?.dmUrl ?: "",
            dmApiKey = saved?.dmApiKey ?: "",
            dmModel = saved?.dmModel ?: "",
            dmConfidenceThreshold = saved?.dmConfidenceThreshold ?: DEFAULT_DM_CONFIDENCE_THRESHOLD,
            dmTargetBatchSize = saved?.dmTargetBatchSize ?: 5,
        )

    private fun updateState(transform: (NeuralNetworkState) -> NeuralNetworkState) {
        state.update { workflow ->
            val previous = workflow.neuralNetwork
            val next = transform(previous)
            val connectionChanged = previous.llmUrl != next.llmUrl ||
                previous.llmApiKey != next.llmApiKey ||
                previous.llmSettings.useDecisionModelConnection != next.llmSettings.useDecisionModelConnection
            val llmConnectionStatus = if (connectionChanged || previous.llmSettings.model != next.llmSettings.model) {
                DmConnectionStatus.None
            } else {
                next.llmConnectionStatus
            }
            workflow.copy(neuralNetwork = next.copy(
                llmModels = if (connectionChanged) LlmModelList.Idle else next.llmModels,
                llmConnectionStatus = llmConnectionStatus,
            ))
        }
    }

    fun updateLlmSettings(transform: (LlmSettings) -> LlmSettings) {
        val previous = state.value.neuralNetwork.llmSettings
        val next = transform(previous)
        if (next == previous) return
        llmSettingsStore.save(next)
        updateState { it.copy(llmSettings = next) }
    }

    fun fetchLlmModels() {
        val request = LlmModelList.Loading()
        val previous = state.getAndUpdate { workflow ->
            val settings = workflow.neuralNetwork
            if (settings.llmUrl.isBlank() || settings.llmModels is LlmModelList.Loading) {
                workflow
            } else {
                workflow.copy(neuralNetwork = settings.copy(llmModels = request))
            }
        }.neuralNetwork
        if (previous.llmUrl.isBlank() || previous.llmModels is LlmModelList.Loading) return

        scope.launch {
            var result: LlmModelList = LlmModelList.Idle
            try {
                result = LlmModelList.Loaded(dmService.fetchModels(previous.llmUrl, previous.llmApiKey))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                result = LlmModelList.Failed
            } finally {
                updateState { current ->
                    if (current.llmModels === request) current.copy(llmModels = result) else current
                }
            }
        }
    }

    suspend fun mapVulnerabilityToTechniques(
        endpoint: String,
        settings: NeuralNetworkState,
        vulnerabilityKeywords: Map<String, List<String>>,
        techniques: List<Technique>,
        techniqueKeywords: Map<String, List<String>>,
        onProgress: (completed: Long, total: Long) -> Unit,
    ) = dmService.mapVulnerabilityToTechniques(
        endpoint = endpoint,
        apiKey = settings.dmApiKey,
        model = settings.dmModel,
        vulnerabilityKeywords = vulnerabilityKeywords,
        mitreTechniques = techniques,
        techniqueKeywords = techniqueKeywords,
        batchSize = settings.dmTargetBatchSize,
        onProgress = onProgress,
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

    suspend fun checkModelConnections(): Boolean {
        while (true) {
            val settings = state.value.neuralNetwork
            val dmConnection = settings.dmConnection()
            val llmConnection = settings.llmConnection()
            val (dmStatus, llmStatus) = coroutineScope {
                val dmCheck = async { checkConnection(dmConnection) }
                val llmCheck = async { checkConnection(llmConnection) }
                dmCheck.await() to llmCheck.await()
            }
            val latest = state.getAndUpdate { workflow ->
                val current = workflow.neuralNetwork
                if (current.dmConnection() == dmConnection && current.llmConnection() == llmConnection) {
                    workflow.copy(neuralNetwork = current.copy(
                        dmConnectionStatus = dmStatus,
                        llmConnectionStatus = llmStatus,
                    ))
                } else {
                    workflow
                }
            }.neuralNetwork
            if (latest.dmConnection() == dmConnection && latest.llmConnection() == llmConnection) {
                if (dmStatus == DmConnectionStatus.Connected) saveDmSettings()
                return dmStatus == DmConnectionStatus.Connected && llmStatus == DmConnectionStatus.Connected
            }
        }
    }

    private suspend fun checkConnection(connection: ModelConnection): DmConnectionStatus {
        if (connection.url.isBlank() || connection.model.isBlank()) return DmConnectionStatus.None
        val hasModel = try {
            withTimeoutOrNull(10.seconds) {
                connection.model.trim() in dmService.fetchModels(connection.url, connection.apiKey)
            } == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        return if (hasModel) DmConnectionStatus.Connected else DmConnectionStatus.Failed
    }

    private fun NeuralNetworkState.dmConnection() = ModelConnection(dmUrl, dmApiKey, dmModel)

    private fun NeuralNetworkState.llmConnection() = ModelConnection(llmUrl, llmApiKey, llmSettings.model)

    private data class ModelConnection(val url: String, val apiKey: String, val model: String)

}

internal data class NeuralNetworkState(
    val dmUrl: String = "",
    val dmApiKey: String = "",
    val dmModel: String = "",
    val dmConfidenceThreshold: Float = DEFAULT_DM_CONFIDENCE_THRESHOLD,
    val dmTargetBatchSize: Int = 5,
    val availableDmModels: List<String> = emptyList(),
    val isDmModelsLoading: Boolean = false,
    val dmConnectionStatus: DmConnectionStatus = DmConnectionStatus.None,
    val dmRequestError: DmRequestError? = null,
    val llmConnectionStatus: DmConnectionStatus = DmConnectionStatus.None,
    val llmSettings: LlmSettings = LlmSettings(),
    val llmModels: LlmModelList = LlmModelList.Idle,
) {
    val isVulnerabilityMappingConfigured: Boolean
        get() = dmConnectionStatus == DmConnectionStatus.Connected && llmConnectionStatus == DmConnectionStatus.Connected
    val llmUrl: String get() = if (llmSettings.useDecisionModelConnection) dmUrl else llmSettings.customUrl
    val llmApiKey: String get() = if (llmSettings.useDecisionModelConnection) dmApiKey else llmSettings.customApiKey
}

internal sealed interface LlmModelList {
    data object Idle : LlmModelList
    class Loading : LlmModelList
    data class Loaded(val names: List<String>) : LlmModelList
    data object Failed : LlmModelList
}

enum class DmConnectionStatus {
    None,
    Connected,
    Failed
}

data class DmRequestError(
    val statusCode: Int?,
    val errorCode: String?,
    val message: String
)
