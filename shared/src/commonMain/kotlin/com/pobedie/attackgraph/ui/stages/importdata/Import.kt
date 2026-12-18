package com.pobedie.attackgraph.ui.stages.importdata

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import attackgraph.shared.generated.resources.dm_model_hint
import attackgraph.shared.generated.resources.dm_model_warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.pobedie.attackgraph.ui.theme.*
import androidx.compose.ui.unit.dp
import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.atlas_file_loaded
import attackgraph.shared.generated.resources.atlas_source
import attackgraph.shared.generated.resources.fstek_source
import attackgraph.shared.generated.resources.connecting_status
import attackgraph.shared.generated.resources.connection_failed
import attackgraph.shared.generated.resources.connection_success
import attackgraph.shared.generated.resources.retry_source
import attackgraph.shared.generated.resources.update_source
import attackgraph.shared.generated.resources.import_button
import attackgraph.shared.generated.resources.llm_model_size_hint
import attackgraph.shared.generated.resources.llm_model_warning
import attackgraph.shared.generated.resources.llm_models_load_error
import attackgraph.shared.generated.resources.llm_settings_title
import attackgraph.shared.generated.resources.llm_use_dm_connection
import attackgraph.shared.generated.resources.dm_api_key_label
import attackgraph.shared.generated.resources.dm_model_label
import attackgraph.shared.generated.resources.dm_settings_title
import attackgraph.shared.generated.resources.dm_url_label
import attackgraph.shared.generated.resources.fstek_last_updated
import attackgraph.shared.generated.resources.fstek_xml_loaded
import attackgraph.shared.generated.resources.fstek_xml_loading
import attackgraph.shared.generated.resources.theme_dark
import attackgraph.shared.generated.resources.theme_light
import attackgraph.shared.generated.resources.language_english
import attackgraph.shared.generated.resources.language_russian
import com.pobedie.attackgraph.ui.Language
import com.pobedie.attackgraph.ui.LlmModelList
import com.pobedie.attackgraph.ui.DmConnectionStatus
import com.pobedie.attackgraph.ui.ImportViewState
import com.pobedie.attackgraph.ui.MainViewState
import com.pobedie.attackgraph.ui.NeuralNetworkModel
import com.pobedie.attackgraph.ui.NeuralNetworkState
import com.pobedie.attackgraph.ui.components.DmAdvancedSettings
import org.jetbrains.compose.resources.stringResource
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import attackgraph.shared.generated.resources.ic_floder
import org.jetbrains.compose.resources.painterResource
import java.awt.FileDialog
import java.awt.Frame
import attackgraph.shared.generated.resources.local_sources
import attackgraph.shared.generated.resources.browse_local
import attackgraph.shared.generated.resources.invalid_local
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation


@Composable
internal fun ImportStage(
    viewModel: ImportViewModel,
    state: ImportViewState,
    isVulnerabilityMappingInProgress: Boolean,
    main: MainViewState,
    settings: NeuralNetworkState,
    neuralNetwork: NeuralNetworkModel,
    onToggleTheme: () -> Unit,
    onLanguageChanged: (Language) -> Unit,
){
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 16.dp, bottom = 80.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(DialogBackground)
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
            ,
            horizontalAlignment = Alignment.Start
        ) {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val editable = !state.isAtlasImportInProgress
                val atlasBusy = state.atlasFetching || state.isAtlasImportInProgress
                ImportSourceSection(
                    title = stringResource(Res.string.atlas_source),
                    localMode = state.localMode,
                    localPath = state.localAtlasPath,
                    localExtensions = listOf("yaml", "yml"),
                    localEnabled = editable,
                    onLocalFileSelected = viewModel::selectAtlas,
                    updateAvailable = state.atlasUpdateAvailable,
                    updateEnabled = !atlasBusy,
                    onUpdate = { viewModel.refreshAtlas(download = true) },
                ) {
                    if (state.atlasFetching) CircularProgressIndicator()
                    if (state.filePath.isNotBlank()) {
                        Text(stringResource(Res.string.atlas_file_loaded, File(state.filePath).name))
                    }
                    state.fileError?.let {
                        Text(it, color = ErrorColor)
                        Button(onClick = { viewModel.refreshAtlas() }, enabled = !atlasBusy) {
                            Text(stringResource(Res.string.retry_source))
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                ImportSourceSection(
                    title = stringResource(Res.string.fstek_source),
                    localMode = state.localMode,
                    localPath = state.localFstekPath,
                    localExtensions = listOf("xml", "zip"),
                    localEnabled = editable,
                    onLocalFileSelected = viewModel::selectFstek,
                    updateAvailable = state.fstekUpdateAvailable,
                    updateEnabled = !state.isFstekImportInProgress,
                    onUpdate = { viewModel.refreshFstek(download = true) },
                ) {
                    if (state.fstekImportError != null) {
                        Button(onClick = { viewModel.refreshFstek() }, enabled = !state.isFstekImportInProgress) {
                            Text(stringResource(Res.string.retry_source))
                        }
                    }
                    if (state.isFstekImportInProgress) {
                        Text(stringResource(Res.string.fstek_xml_loading))
                    } else {
                        state.automaticFstek?.let { data ->
                            Text(
                                text = stringResource(Res.string.fstek_xml_loaded, File(data.path).name, data.catalog.size)
                            )
                            state.fstekLastUpdated?.let { date ->
                                val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                                    .withLocale(Locale.forLanguageTag(main.language.code))
                                Text(stringResource(Res.string.fstek_last_updated, date.format(formatter)))
                            }
                        }
                    }
                    state.fstekImportError?.let { error ->
                        Text(error, color = ErrorColor)
                    }
                }
                if (state.localMode) {
                    state.localError?.let { Text(it, color = ErrorColor) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().toggleable(
                        value = state.localMode,
                        enabled = editable,
                        role = Role.Checkbox,
                        onValueChange = viewModel::setLocalMode,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(checked = state.localMode, enabled = editable, onCheckedChange = null)
                    Text(stringResource(Res.string.local_sources))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            DmSettingsSection(settings, neuralNetwork)
            Spacer(modifier = Modifier.height(16.dp))
            LlmSettingsSection(settings, neuralNetwork)
            Spacer(modifier = Modifier.height(16.dp))
            DmAdvancedSettings(
                confidenceThreshold = settings.dmConfidenceThreshold,
                onConfidenceThresholdChange = neuralNetwork::updateDmConfidenceThreshold,
                targetBatchSize = settings.dmTargetBatchSize,
                onTargetBatchSizeChange = neuralNetwork::updateDmTargetBatchSize,
                onValueChangeFinished = neuralNetwork::saveDmSettings,
                keywordCacheResetStatus = state.keywordCacheResetStatus,
                isVulnerabilityMappingInProgress = isVulnerabilityMappingInProgress,
                onResetKeywordCache = viewModel::resetKeywordCache,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)
            )
        }

        // Language selector
        var isMenuExpanded by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { isMenuExpanded = true },
                    shape = RoundedCornerShape(8.dp),
                    interactionSource = MutableInteractionSource(),
                    colors = ButtonDefaults.buttonColors(containerColor = SecondaryButtonBackground)
                ) {
                    val currentLangLabel = when (main.language) {
                        Language.English -> stringResource(Res.string.language_english)
                        Language.Russian -> stringResource(Res.string.language_russian)
                    }
                    Text(
                        text = currentLangLabel,
                        color = PrimaryTextColor
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = { onToggleTheme() },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SecondaryButtonBackground)
                ) {
                    Text(
                        text = stringResource(if (main.isDarkMode) Res.string.theme_dark else Res.string.theme_light),
                        color = PrimaryTextColor
                    )
                }
            }

            DropdownMenu(
                expanded = isMenuExpanded,
                onDismissRequest = { isMenuExpanded = false },
                modifier = Modifier.background(DropdownMenuBackground)
            ) {
                Language.entries.forEach { lang ->
                    DropdownMenuItem(
                        text = {
                            val label = when (lang) {
                                Language.English -> stringResource(Res.string.language_english)
                                Language.Russian -> stringResource(Res.string.language_russian)
                            }
                            Text(
                                text = label,
                                color = PrimaryTextColor
                            )
                        },
                        onClick = {
                            onLanguageChanged(lang)
                            isMenuExpanded = false
                        }
                    )
                }
            }

            Button(
                onClick = { viewModel.importAtlasData() },
                enabled = state.canImport
            ) {
                if (state.isCheckingModelConnections) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(Res.string.connecting_status))
                } else {
                    Text(stringResource(Res.string.import_button))
                }
            }
        }
    }
}

@Composable
private fun FileSelectionField(
    filePath: String,
    prompt: String,
    onClick: () -> Unit,
    isFileError: Boolean,
    isEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val contentColor = when {
        !isEnabled -> DisabledLabelColor
        isFileError -> ErrorColor
        filePath.isBlank() -> UnfocusedLabelColor
        else -> PrimaryTextColor
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp, max = 80.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(InputFieldBackground)
            .clickable(
                enabled = isEnabled,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            text = filePath.ifBlank { prompt },
            color = contentColor
        )
        Icon(
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .size(24.dp),
            painter = painterResource(Res.drawable.ic_floder),
            tint = contentColor,
            contentDescription = prompt
        )

    }
}

private fun openFilePicker(title: String, allowedExtensions: List<String>): File? {
    val window = Frame(title)
    val dialog = FileDialog(window, title, FileDialog.LOAD)
    try {
        window.setSize(800, 600)
        window.setLocationRelativeTo(null)
        dialog.setFilenameFilter { _, name ->
            allowedExtensions.any { name.endsWith(".$it", ignoreCase = true) }
        }
        dialog.isVisible = true
        return dialog.file?.let { File(dialog.directory, it) }
    } finally {
        dialog.dispose()
        window.dispose()
    }
}

@Composable
private fun ImportSourceSection(
    title: String,
    localMode: Boolean,
    localPath: String,
    localExtensions: List<String>,
    localEnabled: Boolean,
    onLocalFileSelected: (String) -> Unit,
    updateAvailable: Boolean,
    updateEnabled: Boolean,
    onUpdate: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .heightIn(min = 80.dp)
                .weight(1f)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (localMode) {
            val formats = localExtensions.joinToString(", ") { ".$it" }
            var invalid by remember { mutableStateOf(false) }
            val prompt = stringResource(Res.string.browse_local, formats)
            FileSelectionField(
                filePath = localPath,
                prompt = prompt,
                isFileError = invalid,
                isEnabled = localEnabled,
                onClick = {
                    openFilePicker("$title — $prompt", localExtensions)?.let { file ->
                        invalid = !file.isFile || !file.canRead() || file.extension.lowercase() !in localExtensions
                        onLocalFileSelected(if (invalid) "" else file.absolutePath)
                    }
                },
            )
            if (invalid) Text(stringResource(Res.string.invalid_local, formats), color = ErrorColor)
            } else {
                content()
            }
        }
        if (!localMode && updateAvailable) {
            Button(onClick = onUpdate, enabled = updateEnabled) {
                Text(stringResource(Res.string.update_source))
            }
        }
    }
}

@Composable
private fun DmSettingsSection(settings: NeuralNetworkState, neuralNetwork: NeuralNetworkModel) {
    val fieldModifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)

    Text(
        modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp),
        text = stringResource(Res.string.dm_settings_title),
        style = MaterialTheme.typography.titleLarge
    )

    ModelConnectionField(
        label = stringResource(Res.string.dm_url_label),
        value = settings.dmUrl,
        onValueChange = neuralNetwork::updateDmUrl,
        modifier = fieldModifier
    )

    ModelConnectionField(
        label = stringResource(Res.string.dm_api_key_label),
        value = settings.dmApiKey,
        isApiField = true,
        onValueChange = neuralNetwork::updateDmApiKey,
        modifier = fieldModifier
    )

    Text(
        text = stringResource(Res.string.dm_model_warning),
        modifier = fieldModifier,
        style = MaterialTheme.typography.bodyMedium,
        color = WarningColor
    )
    ModelSelectionField(
        label = stringResource(Res.string.dm_model_label),
        value = settings.dmModel,
        options = settings.availableDmModels,
        isLoading = settings.isDmModelsLoading,
        onValueChange = neuralNetwork::updateDmModel,
        onExpanded = neuralNetwork::fetchDmModels,
        modifier = fieldModifier
    )

    Text(
        text = stringResource(Res.string.dm_model_hint),
        style = MaterialTheme.typography.bodySmall,
        modifier = fieldModifier,
    )

    ModelConnectionStatus(settings.dmConnectionStatus)
}

@Composable
private fun LlmSettingsSection(settings: NeuralNetworkState, neuralNetwork: NeuralNetworkModel) {
    val llm = settings.llmSettings
    val fieldModifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)

    Text(
        text = stringResource(Res.string.llm_settings_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = llm.useDecisionModelConnection,
                role = Role.Checkbox,
                onValueChange = { checked ->
                    neuralNetwork.updateLlmSettings { it.copy(useDecisionModelConnection = checked) }
                }
            )
            .padding(horizontal = 22.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Checkbox(checked = llm.useDecisionModelConnection, onCheckedChange = null)
        Text(stringResource(Res.string.llm_use_dm_connection))
    }
    ModelConnectionField(
        label = stringResource(Res.string.dm_url_label),
        value = settings.llmUrl,
        enabled = !llm.useDecisionModelConnection,
        onValueChange = { url -> neuralNetwork.updateLlmSettings { it.copy(customUrl = url) } },
        modifier = fieldModifier
    )
    ModelConnectionField(
        label = stringResource(Res.string.dm_api_key_label),
        value = settings.llmApiKey,
        isApiField = true,
        enabled = !llm.useDecisionModelConnection,
        onValueChange = { key -> neuralNetwork.updateLlmSettings { it.copy(customApiKey = key) } },
        modifier = fieldModifier
    )
    Text(
        text = stringResource(Res.string.llm_model_warning),
        modifier = fieldModifier,
        style = MaterialTheme.typography.bodyMedium,
        color = WarningColor,
    )
    Text(
        text = stringResource(Res.string.llm_model_size_hint),
        style = MaterialTheme.typography.bodyMedium,
        modifier = fieldModifier
    )
    ModelSelectionField(
        label = stringResource(Res.string.dm_model_label),
        value = llm.model,
        options = (settings.llmModels as? LlmModelList.Loaded)?.names.orEmpty(),
        isLoading = settings.llmModels is LlmModelList.Loading,
        onValueChange = { model -> neuralNetwork.updateLlmSettings { it.copy(model = model) } },
        onExpanded = neuralNetwork::fetchLlmModels,
        modifier = fieldModifier
    )
    ModelConnectionStatus(settings.llmConnectionStatus)
    if (settings.llmModels == LlmModelList.Failed) {
        Text(
            text = stringResource(Res.string.llm_models_load_error),
            color = ErrorColor,
            style = MaterialTheme.typography.bodySmall,
            modifier = fieldModifier
        )
    }
}

@Composable
private fun ModelConnectionStatus(status: DmConnectionStatus) {
    if (status == DmConnectionStatus.None) return
    val connected = status == DmConnectionStatus.Connected
    Text(
        text = stringResource(if (connected) Res.string.connection_success else Res.string.connection_failed),
        color = if (connected) StatusSuccess else ErrorColor,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
    )
}

@Composable
private fun ModelConnectionField(
    label: String,
    value: String,
    isApiField: Boolean = false,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var isFocused by remember { mutableStateOf(false) }
    val showText = !isApiField || (enabled && isFocused)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        label = { Text(text = label) },
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focusState ->
                isFocused = focusState.isFocused
            },
        singleLine = true,
        visualTransformation = if (showText) VisualTransformation.None else PasswordVisualTransformation(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = InputFieldBackground,
            unfocusedContainerColor = InputFieldBackground,
            focusedTextColor = PrimaryTextColor,
            unfocusedTextColor = PrimaryTextColor,
            focusedLabelColor = FocusedLabelColor,
            unfocusedLabelColor = UnfocusedLabelColor,
            focusedBorderColor = SelectedBorderColor,
            unfocusedBorderColor = TransparentColor,
            disabledTextColor = DisabledLabelColor,
            disabledLabelColor = DisabledLabelColor,
            disabledBorderColor = UnfocusedLabelColor
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSelectionField(
    label: String,
    value: String,
    options: List<String>,
    isLoading: Boolean,
    onValueChange: (String) -> Unit,
    onExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = {
            expanded = it
            if (it) onExpanded()
        },
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(text = label) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable, enabled = false),
            trailingIcon = {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                } else {
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.SecondaryEditable)
                    )
                }
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = InputFieldBackground,
                unfocusedContainerColor = InputFieldBackground,
                focusedTextColor = PrimaryTextColor,
                unfocusedTextColor = PrimaryTextColor,
                focusedLabelColor = FocusedLabelColor,
                unfocusedLabelColor = UnfocusedLabelColor,
                focusedBorderColor = SelectedBorderColor,
                unfocusedBorderColor = TransparentColor
            )
        )

        ExposedDropdownMenu(
            expanded = expanded && options.isNotEmpty(),
            onDismissRequest = { expanded = false },
            containerColor = DropdownMenuBackground
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(text = option, color = PrimaryTextColor) },
                    onClick = {
                        onValueChange(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
