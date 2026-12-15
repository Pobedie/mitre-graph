package com.pobedie.attackgraph.ui

import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.host_name_format
import com.pobedie.attackgraph.core.AttackVectorService
import com.pobedie.attackgraph.core.LlmSettingsStore
import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.PathfinderService
import com.pobedie.attackgraph.core.entity.Host
import com.pobedie.attackgraph.network.DmService
import com.pobedie.attackgraph.network.LlmService
import com.pobedie.attackgraph.ui.stages.firewallmapping.FirewallMappingViewModel
import com.pobedie.attackgraph.ui.stages.foundvulnerabilities.FoundVulnerabilitiesViewModel
import com.pobedie.attackgraph.ui.stages.graph.building.GraphBuildingViewModel
import com.pobedie.attackgraph.ui.stages.graph.results.PossibleAttackVectorsViewModel
import com.pobedie.attackgraph.ui.stages.importdata.ImportViewModel
import com.pobedie.attackgraph.ui.stages.systemconfiguration.SystemConfigurationViewModel
import com.pobedie.attackgraph.ui.stages.techniqueselection.TechniqueSelectionViewModel
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getString
import java.util.Locale
import java.util.UUID

class MainViewModel private constructor(
    scope: CoroutineScope,
    mainRepository: MainRepository,
    attackVectorService: AttackVectorService,
    pathfinderService: PathfinderService,
    dmService: DmService,
    llmService: LlmService,
) {
    companion object {
        fun create(
            scope: CoroutineScope,
            mainRepository: MainRepository
        ): MainViewModel {
            val httpClient = HttpClient {
                install(HttpTimeout) {
                    connectTimeoutMillis = 20_000
                    socketTimeoutMillis = 6000_000
                    requestTimeoutMillis = 3000_000
                }
                install(ContentNegotiation) {
                    json(Json {
                        prettyPrint = true
                        isLenient = true
                        ignoreUnknownKeys = true
                        encodeDefaults = true
                    })
                }
            }
            return MainViewModel(
                scope = scope,
                mainRepository = mainRepository,
                attackVectorService = AttackVectorService(),
                pathfinderService = PathfinderService(),
                dmService = DmService(httpClient),
                llmService = LlmService(httpClient),
            )
        }
    }

    private val llmSettingsStore = LlmSettingsStore(mainRepository.settingsDatabase)
    private val mutableState = MutableStateFlow(
        WorkflowState(neuralNetwork = NeuralNetworkState(llmSettings = llmSettingsStore.load()))
    )
    internal val state = mutableState.asStateFlow()

    init {
        applyDesktopLocale(state.value.main.language)
    }

    internal val neuralNetwork = NeuralNetworkModel(scope, mainRepository, dmService, mutableState, llmSettingsStore)
    internal val hosts = HostModel(scope, mutableState)
    private val graph = GraphModel(mutableState)
    internal val mitigations = MitigationModel(scope, mainRepository, mutableState)

    internal val vulnerabilityMapping = FoundVulnerabilitiesViewModel(scope, mainRepository, neuralNetwork, llmService, mutableState)
    internal val importStage = ImportViewModel(
        scope, mainRepository, neuralNetwork, mutableState,
        clearVulnerabilityToTechniquesMapping = vulnerabilityMapping::clear,
        clearKeywordCache = vulnerabilityMapping::clearKeywordCache,
        logToUiConsole = ::logToUiConsole,
    )
    internal val systemConfiguration = SystemConfigurationViewModel(mutableState)
    internal val techniqueSelection = TechniqueSelectionViewModel(
        scope, mainRepository, mutableState, mitigations, ::clearConsole,
    )
    internal val firewallMapping = FirewallMappingViewModel(
        scope, mutableState, graph, ::clearConsole, ::logToUiConsole,
    )
    internal val graphBuilding = GraphBuildingViewModel(
        scope, mainRepository, attackVectorService, mutableState, graph, mitigations, ::clearConsole, ::logToUiConsole,
    )
    internal val possibleAttackVectors = PossibleAttackVectorsViewModel(
        scope, pathfinderService, mutableState, graph, mitigations,
    )

    init {
        scope.launch {
            val initialHostName = getString(Res.string.host_name_format, 1)
            val savedSettings = mainRepository.getUserSettings()
            mutableState.update {
                it.copy(
                    main = it.main.copy(
                        hosts = listOf(Host(initialHostName, UUID.randomUUID().toString(), emptyList())),
                    ),
                    neuralNetwork = neuralNetwork.withSavedSettings(it.neuralNetwork, savedSettings),
                )
            }
        }
        state.onEach {
            mutableState.updateMain { current ->
                current.withResolvedGraphState(current.getResolvedTargetTechniques())
            }
        }.launchIn(scope)
    }

    fun switchToImportStage() {
        clearConsole()
        mutableState.updateMain { it.copy(stage = Stage.Import) }
    }

    fun switchToSystemConfigurationStage() {
        if (!state.value.main.isSystemConfigurationStageAvailable) return
        clearConsole()
        mutableState.updateMain { it.copy(stage = Stage.SystemConfiguration) }
    }

    fun switchToFoundVulnerabilitiesStage() {
        if (!state.value.main.isFoundVulnerabilitiesStageAvailable) return
        clearConsole()
        mutableState.updateMain { it.copy(stage = Stage.FoundVulnerabilities) }
    }

    fun changeLanguage(language: Language) {
        applyDesktopLocale(language)
        mutableState.updateMain {
            it.copy(language = language)
        }
    }

    private fun applyDesktopLocale(language: Language) {
        // Compose Resources on Desktop uses the JVM default locale.
        Locale.setDefault(Locale.forLanguageTag(language.code))
    }

    fun toggleTheme() {
        mutableState.updateMain {
            it.copy(isDarkMode = !it.isDarkMode)
        }
    }

    private fun logToUiConsole(message: String) {
        mutableState.updateMain {
            it.copy(
                consoleText = it.consoleText + (if (it.consoleText.isEmpty()) "" else "\n") + message,
                isConsoleFrozen = false
            )
        }
    }

    fun clearConsole() {
        mutableState.updateMain {
            it.copy(consoleText = "")
        }
    }
}

internal fun MutableStateFlow<WorkflowState>.updateMain(transform: (MainViewState) -> MainViewState) {
    update { it.copy(main = transform(it.main)) }
}
