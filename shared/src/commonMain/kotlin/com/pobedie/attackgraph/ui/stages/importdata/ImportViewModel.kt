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
import com.pobedie.attackgraph.ui.Stage
import com.pobedie.attackgraph.ui.WorkflowState
import com.pobedie.attackgraph.ui.updateMain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import java.io.File

internal class ImportViewModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val state: MutableStateFlow<WorkflowState>,
    private val clearVulnerabilityToTechniquesMapping: suspend () -> Unit,
    private val logToUiConsole: (String) -> Unit,
) {
    fun observeImportState() {
        scope.launch {
            mainRepository.importState.collectLatest { isImportSuccessful ->
                if (isImportSuccessful) {
                    state.updateMain {
                        it.copy(isAtlasImported = true).openSystemConfigurationIfReady()
                    }
                }
            }
        }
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
                state.updateMain {
                    it.copy(
                        importedFstekPath = path,
                        importedVulnerabilities = vulnerabilities,
                        softwareCatalog = catalog
                    ).openSystemConfigurationIfReady()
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

    fun importAtlasData(){
        updateImportState { it.copy(fileError = null) }
        scope.launch {
            try {
                var fileBinary: ByteArray? = null
                if (state.value.importStage.isProvidedAtlasDateSelected) {
                    fileBinary = Res.readBytes(PROVIDED_ATLAS_DATA_PATH)
                } else if (state.value.importStage.filePath.isNotBlank()) {
                    val file = File(state.value.importStage.filePath)
                    if (file.exists()) {
                        fileBinary = withContext(Dispatchers.IO) {
                            file.readBytes()
                        }
                    } else {
                        val error = getString(Res.string.file_not_found_error, state.value.importStage.filePath)
                        updateImportState { it.copy(fileError = error) }
                        logToUiConsole("Error: $error")
                    }
                }

                if (fileBinary != null) {
                    val fileContent = fileBinary.decodeToString()
                    if (fileContent.isNotBlank()) {
                        mainRepository.importMitreAtlasData(fileContent)
                        clearVulnerabilityToTechniquesMapping()
                    } else {
                        val error = getString(Res.string.file_blank_error, state.value.importStage.filePath)
                        updateImportState { it.copy(fileError = error) }
                        logToUiConsole("Error: $error")
                    }
                }
            } catch (e: Exception) {
                val error = getString(Res.string.unexpected_error, e.localizedMessage ?: "")
                updateImportState { it.copy(fileError = error) }
                e.printStackTrace()
            }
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
