package com.pobedie.attackgraph.ui.stages.importdata

import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.file_blank_error
import attackgraph.shared.generated.resources.file_not_found_error
import attackgraph.shared.generated.resources.fstek_xml_expected
import attackgraph.shared.generated.resources.fstek_xml_import_error
import attackgraph.shared.generated.resources.unexpected_error
import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.parseAiVulnerabilitiesFromXml
import com.pobedie.attackgraph.ui.ImportViewState
import com.pobedie.attackgraph.ui.MainViewState
import com.pobedie.attackgraph.ui.NeuralNetworkModel
import com.pobedie.attackgraph.ui.Stage
import com.pobedie.attackgraph.ui.WorkflowState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import java.io.File

internal class ImportViewModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val neuralNetwork: NeuralNetworkModel,
    private val state: MutableStateFlow<WorkflowState>,
    private val clearVulnerabilityToTechniquesMapping: suspend () -> Unit,
    private val logToUiConsole: (String) -> Unit,
) {
    private var manualModeConfirmation: CompletableDeferred<Boolean>? = null

    fun answerManualModeConfirmation(continueInManualMode: Boolean) {
        manualModeConfirmation?.complete(continueInManualMode)
    }

    private fun MainViewState.openSystemConfigurationIfReady(): MainViewState =
        if (stage == Stage.Import && isSystemConfigurationStageAvailable) {
            copy(stage = Stage.SystemConfiguration)
        } else {
            this
        }

    fun importFstekXml(path: String) {
        val previous = state.getAndUpdate {
            if (it.importStage.isFstekImportInProgress) it
            else it.copy(importStage = it.importStage.copy(isFstekImportInProgress = true, fstekImportError = null))
        }
        if (previous.importStage.isFstekImportInProgress) return

        scope.launch {
            try {
                require(path.endsWith(".xml", ignoreCase = true)) {
                    getString(Res.string.fstek_xml_expected)
                }
                val (vulnerabilities, catalog) = withContext(Dispatchers.IO) {
                    val parsed = parseAiVulnerabilitiesFromXml(path)
                    parsed to parsed.flatMap { it.software }.distinct()
                }
                clearVulnerabilityToTechniquesMapping()
                state.update { workflow ->
                    val main = workflow.main.copy(
                        importedFstekPath = path,
                        importedVulnerabilities = vulnerabilities,
                        softwareCatalog = catalog,
                    )
                    workflow.copy(main = if (workflow.importStage.isAtlasImportInProgress) {
                        main
                    } else {
                        main.openSystemConfigurationIfReady()
                    })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = getString(Res.string.fstek_xml_import_error, e.localizedMessage.orEmpty())
                updateImportState { it.copy(fstekImportError = error) }
            } finally {
                updateImportState { it.copy(isFstekImportInProgress = false) }
            }
        }
    }

    fun importAtlasData() {
        val previous = state.getAndUpdate { workflow ->
            if (workflow.importStage.isAtlasImportInProgress) workflow
            else workflow.copy(importStage = workflow.importStage.copy(isAtlasImportInProgress = true, fileError = null))
        }.importStage
        if (previous.isAtlasImportInProgress) return

        scope.launch {
            var completedManualMode: Boolean? = null
            try {
                val fileContent = readAtlasData(previous) ?: return@launch
                updateImportState { it.copy(isCheckingModelConnections = true) }
                val isInManualMode = try {
                    !neuralNetwork.checkModelConnections()
                } finally {
                    updateImportState { it.copy(isCheckingModelConnections = false) }
                }
                if (isInManualMode && !confirmManualMode()) return@launch
                mainRepository.importMitreAtlasData(fileContent)
                clearVulnerabilityToTechniquesMapping()
                completedManualMode = isInManualMode
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = getString(Res.string.unexpected_error, e.localizedMessage.orEmpty())
                updateImportState { it.copy(fileError = error) }
            } finally {
                state.update { workflow ->
                    val main = completedManualMode?.let {
                        workflow.main.copy(isAtlasImported = true, isInManualMode = it).openSystemConfigurationIfReady()
                    } ?: workflow.main
                    workflow.copy(
                        main = main,
                        importStage = workflow.importStage.copy(isAtlasImportInProgress = false),
                    )
                }
            }
        }
    }

    private suspend fun readAtlasData(source: ImportViewState): String? {
        val bytes = if (source.isProvidedAtlasDateSelected) {
            Res.readBytes(PROVIDED_ATLAS_DATA_PATH)
        } else {
            if (source.filePath.isBlank()) return null
            val file = File(source.filePath)
            if (!file.exists()) {
                reportAtlasError(getString(Res.string.file_not_found_error, source.filePath))
                return null
            }
            withContext(Dispatchers.IO) { file.readBytes() }
        }
        val content = bytes.decodeToString()
        if (content.isNotBlank()) return content
        reportAtlasError(getString(Res.string.file_blank_error, source.filePath))
        return null
    }

    private fun reportAtlasError(error: String) {
        updateImportState { it.copy(fileError = error) }
        logToUiConsole("Error: $error")
    }

    private suspend fun confirmManualMode(): Boolean {
        val answer = CompletableDeferred<Boolean>()
        manualModeConfirmation = answer
        updateImportState { it.copy(needsManualModeConfirmation = true) }
        return try {
            answer.await()
        } finally {
            manualModeConfirmation = null
            updateImportState { it.copy(needsManualModeConfirmation = false) }
        }
    }

    fun selectFile(
        path: String? = null,
        useDefault: Boolean = false
    ) {
        updateImportState {
            it.copy(
                filePath = path ?: it.filePath,
                isProvidedAtlasDateSelected = useDefault
            )
        }
    }

    private fun updateImportState(transform: (ImportViewState) -> ImportViewState) {
        state.update { it.copy(importStage = transform(it.importStage)) }
    }
}

private const val PROVIDED_ATLAS_DATA_PATH = "files/ATLAS-2026.05.yaml"
