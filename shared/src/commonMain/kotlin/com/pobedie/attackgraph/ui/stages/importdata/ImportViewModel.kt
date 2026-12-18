package com.pobedie.attackgraph.ui.stages.importdata

import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.atlas_source
import attackgraph.shared.generated.resources.fstek_source
import attackgraph.shared.generated.resources.source_check
import attackgraph.shared.generated.resources.cached_source
import attackgraph.shared.generated.resources.download_source
import attackgraph.shared.generated.resources.source_ready
import attackgraph.shared.generated.resources.fstek_update_found
import attackgraph.shared.generated.resources.source_check_failed
import attackgraph.shared.generated.resources.unexpected_error
import com.pobedie.attackgraph.core.MainRepository
import com.pobedie.attackgraph.core.parseAiVulnerabilitiesFromXml
import com.pobedie.attackgraph.ui.FstekData
import com.pobedie.attackgraph.ui.ImportViewState
import com.pobedie.attackgraph.ui.KeywordCacheResetStatus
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
import com.pobedie.attackgraph.core.parseLocalFstek
import attackgraph.shared.generated.resources.local_fstek_failed

internal class ImportViewModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val neuralNetwork: NeuralNetworkModel,
    private val state: MutableStateFlow<WorkflowState>,
    private val clearVulnerabilityToTechniquesMapping: suspend () -> Unit,
    private val clearKeywordCache: suspend () -> Unit,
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

    private val logger = java.util.logging.Logger.getLogger(ImportViewModel::class.java.name)

    private fun log(message: String) {
        logger.info(message)
        logToUiConsole(message)
    }

    private val cache = com.pobedie.attackgraph.core.ImportFileCache(mainRepository)

    init {
        refreshAtlas()
        refreshFstek()
    }

    fun resetKeywordCache() {
        val previous = state.getAndUpdate { workflow ->
            if (workflow.importStage.keywordCacheResetStatus == KeywordCacheResetStatus.Resetting ||
                workflow.vulnerabilityMapping.isVulnerabilityMappingInProgress
            ) {
                workflow
            } else {
                workflow.copy(
                    importStage = workflow.importStage.copy(keywordCacheResetStatus = KeywordCacheResetStatus.Resetting),
                )
            }
        }
        if (previous.importStage.keywordCacheResetStatus == KeywordCacheResetStatus.Resetting ||
            previous.vulnerabilityMapping.isVulnerabilityMappingInProgress
        ) return

        scope.launch {
            val status = try {
                clearKeywordCache()
                KeywordCacheResetStatus.Cleared
            } catch (e: CancellationException) {
                updateImportState { it.copy(keywordCacheResetStatus = KeywordCacheResetStatus.Idle) }
                throw e
            } catch (e: Exception) {
                logger.log(java.util.logging.Level.WARNING, "Keyword cache reset failed", e)
                KeywordCacheResetStatus.Failed
            }
            updateImportState { it.copy(keywordCacheResetStatus = status) }
        }
    }

    fun selectAtlas(path: String) = updateImportState { it.copy(localAtlasPath = path, localError = null) }

    fun selectFstek(path: String) = updateImportState { it.copy(localFstekPath = path, localError = null) }

    fun setLocalMode(enabled: Boolean) {
        updateImportState { it.copy(localMode = enabled) }
    }

    fun refreshAtlas(download: Boolean = false) {
        val previous = state.getAndUpdate { workflow ->
            val importStage = workflow.importStage
            if (importStage.atlasFetching || importStage.isAtlasImportInProgress) workflow
            else workflow.copy(importStage = importStage.copy(atlasFetching = true))
        }.importStage
        if (previous.atlasFetching || previous.isAtlasImportInProgress) return
        scope.launch(Dispatchers.IO) {
            try {
                updateImportState { it.copy(fileError = null) }
                val source = getString(Res.string.atlas_source)
                log(getString(Res.string.source_check, source))
                val current = cache.cached("atlas")
                if (current != null) log(getString(Res.string.cached_source, current.name))
                updateImportState { it.copy(filePath = current?.path.orEmpty()) }
                val latest = cache.latestAtlasRelease()
                val updateAvailable = current != null && current.name != latest
                val selected = if (current == null || (download && updateAvailable)) {
                    log(getString(Res.string.download_source, latest))
                    cache.downloadAtlas(latest, current)
                } else {
                    current
                }
                updateImportState {
                    it.copy(filePath = selected.path, atlasUpdateAvailable = selected.name != latest)
                }
                log(getString(Res.string.source_ready, selected.name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.log(java.util.logging.Level.WARNING, "ATLAS refresh failed", e)
                val message = getString(Res.string.source_check_failed, getString(Res.string.atlas_source))
                updateImportState { it.copy(fileError = message) }
                logToUiConsole(message)
            } finally {
                updateImportState { it.copy(atlasFetching = false) }
            }
        }
    }

    fun refreshFstek(download: Boolean = false) {
        val previous = state.getAndUpdate { it.copy(importStage = it.importStage.copy(isFstekImportInProgress = true)) }
        if (previous.importStage.isFstekImportInProgress) return
        scope.launch(Dispatchers.IO) {
            try {
                updateImportState { it.copy(fstekImportError = null) }
                val source = getString(Res.string.fstek_source)
                log(getString(Res.string.source_check, source))
                val current = cache.cached("fstek")
                if (current != null) log(getString(Res.string.cached_source, current.name))
                if (current == null || download) {
                    log(getString(Res.string.download_source, source))
                    val (file, vulnerabilities) = cache.downloadFstek(current)
                    loadFstek(file, vulnerabilities)
                    log(getString(Res.string.source_ready, source))
                    updateImportState { it.copy(fstekUpdateAvailable = false) }
                } else {
                    if (state.value.importStage.automaticFstek?.path != current.path) {
                        loadFstek(current, parseAiVulnerabilitiesFromXml(current.path))
                    }
                    val changed = cache.fstekChanged()
                    log(if (changed) getString(Res.string.fstek_update_found) else getString(Res.string.source_ready, source))
                    updateImportState { it.copy(fstekUpdateAvailable = changed) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.log(java.util.logging.Level.WARNING, "FSTEK refresh failed", e)
                val message = getString(Res.string.source_check_failed, getString(Res.string.fstek_source))
                updateImportState { it.copy(fstekImportError = message) }
                logToUiConsole(message)
            } finally {
                updateImportState { it.copy(isFstekImportInProgress = false) }
            }
        }
    }

    private suspend fun loadFstek(file: File, vulnerabilities: List<com.pobedie.attackgraph.core.entity.FstekAiVulnerability>) {
        val data = FstekData(file.path, vulnerabilities)
        val lastUpdated = cache.fstekLastUpdated(file)
        clearVulnerabilityToTechniquesMapping()
        state.update { workflow ->
            val updated = workflow.importStage.copy(
                automaticFstek = data,
                fstekLastUpdated = lastUpdated,
            )
            if (workflow.importStage.localMode) return@update workflow.copy(importStage = updated)
            val main = workflow.main.copy(importedFstekPath = file.path, importedVulnerabilities = vulnerabilities, softwareCatalog = data.catalog)
            workflow.copy(
                main = if (workflow.importStage.isAtlasImportInProgress) main else main.openSystemConfigurationIfReady(),
                importStage = updated,
            )
        }
    }

    fun importAtlasData() {
        val previous = state.getAndUpdate { workflow ->
            val importStage = workflow.importStage
            if (!importStage.canImport) workflow
            else workflow.copy(importStage = importStage.copy(
                isAtlasImportInProgress = true,
                localError = null,
                fileError = if (importStage.localMode) importStage.fileError else null,
            ))
        }.importStage
        if (!previous.canImport) return

        scope.launch {
            var completedManualMode: Boolean? = null
            var localData: FstekData? = null
            try {
                localData = if (previous.localMode) {
                    val file = File(previous.localFstekPath)
                    try {
                        withContext(Dispatchers.IO) {
                            FstekData(file.path, parseLocalFstek(file))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logger.log(java.util.logging.Level.WARNING, "Local FSTEK import failed", e)
                        val message = getString(Res.string.local_fstek_failed)
                        updateImportState { it.copy(localError = message) }
                        return@launch
                    }
                } else null
                val fileContent = withContext(Dispatchers.IO) {
                    val path = if (previous.localMode) previous.localAtlasPath else previous.filePath
                    File(path).readText()
                }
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
                updateImportState {
                    if (previous.localMode) it.copy(localError = error) else it.copy(fileError = error)
                }
            } finally {
                state.update { workflow ->
                    val main = completedManualMode?.let {
                        val data = localData ?: workflow.importStage.automaticFstek
                        workflow.main.copy(
                            isAtlasImported = true,
                            isInManualMode = it,
                            importedFstekPath = data?.path,
                            importedVulnerabilities = data?.vulnerabilities.orEmpty(),
                            softwareCatalog = data?.catalog.orEmpty(),
                        ).openSystemConfigurationIfReady()
                    } ?: workflow.main
                    workflow.copy(
                        main = main,
                        importStage = workflow.importStage.copy(isAtlasImportInProgress = false),
                    )
                }
            }
        }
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

    private fun updateImportState(transform: (ImportViewState) -> ImportViewState) {
        state.update { it.copy(importStage = transform(it.importStage)) }
    }
}
