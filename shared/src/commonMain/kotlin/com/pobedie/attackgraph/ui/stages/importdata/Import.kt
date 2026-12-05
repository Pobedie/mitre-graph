package com.pobedie.attackgraph.ui.stages.importdata

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.rememberScrollState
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
import com.pobedie.attackgraph.ui.theme.*
import androidx.compose.ui.unit.dp
import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.connect_button
import attackgraph.shared.generated.resources.connecting_status
import attackgraph.shared.generated.resources.connection_failed
import attackgraph.shared.generated.resources.connection_success
import attackgraph.shared.generated.resources.ic_floder
import attackgraph.shared.generated.resources.import_button
import attackgraph.shared.generated.resources.import_from_file_title
import attackgraph.shared.generated.resources.dm_api_key_label
import attackgraph.shared.generated.resources.dm_model_label
import attackgraph.shared.generated.resources.dm_settings_title
import attackgraph.shared.generated.resources.dm_url_label
import attackgraph.shared.generated.resources.or_use_included_data
import attackgraph.shared.generated.resources.select_yaml_file_content_desc
import attackgraph.shared.generated.resources.select_yaml_file_dialog_title
import attackgraph.shared.generated.resources.select_yaml_file_placeholder
import attackgraph.shared.generated.resources.select_fstek_xml_file
import attackgraph.shared.generated.resources.fstek_xml_loaded
import attackgraph.shared.generated.resources.fstek_xml_loading
import attackgraph.shared.generated.resources.system_configuration_import_required
import attackgraph.shared.generated.resources.use_included_data_checkbox
import com.pobedie.attackgraph.ui.Language
import com.pobedie.attackgraph.ui.DmConnectionStatus
import com.pobedie.attackgraph.ui.ImportViewState
import com.pobedie.attackgraph.ui.MainViewState
import com.pobedie.attackgraph.ui.NeuralNetworkModel
import com.pobedie.attackgraph.ui.NeuralNetworkState
import com.pobedie.attackgraph.ui.components.DmConfidenceSlider
import com.pobedie.attackgraph.ui.components.DmAdvancedSettings
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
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
                .padding(bottom = 16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(DialogBackground)
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
            ,
            horizontalAlignment = Alignment.Start
        ) {

            Text(
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp),
                text = stringResource(Res.string.import_from_file_title),
                style = MaterialTheme.typography.titleLarge
            )
            FileSelectionField(
                modifier = Modifier.padding(horizontal = 22.dp),
                filePath = state.filePath,
                onClick = {
                    viewModel.selectFile(
                        path = openFilePicker(),
                        useDefault = false
                    )
                },
                isFileError = state.fileError != null,
                isEnabled = !state.isProvidedAtlasDateSelected
            )

            AnimatedVisibility(
                visible = state.fileError != null
            ) {
                Text(
                    text = state.fileError.orEmpty(),
                    color = ErrorColor,
                    modifier = Modifier.padding(horizontal = 22.dp)
                )
            }

            Text(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .padding( horizontal = 16.dp),
                text = stringResource(Res.string.or_use_included_data),
                style = MaterialTheme.typography.titleLarge
            )
            Row(
                modifier = Modifier.padding(horizontal = 8.dp,),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = state.isProvidedAtlasDateSelected,
                    onCheckedChange = { viewModel.selectFile(useDefault = !state.isProvidedAtlasDateSelected) },
                )
                Text(
                    text = stringResource(Res.string.use_included_data_checkbox),
                )
            }

            if (!main.isSystemConfigurationStageAvailable) {
                Text(
                    text = stringResource(Res.string.system_configuration_import_required),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)
                )
            }

            val xmlPickerTitle = stringResource(Res.string.select_fstek_xml_file)
            Button(
                modifier = Modifier.padding(horizontal = 22.dp),
                enabled = !state.isFstekImportInProgress,
                onClick = {
                    openFilePicker(title = xmlPickerTitle, extension = ".xml")
                        ?.let(viewModel::importFstekXml)
                }
            ) {
                Text(xmlPickerTitle)
            }
            if (state.isFstekImportInProgress) {
                Text(
                    text = stringResource(Res.string.fstek_xml_loading),
                    modifier = Modifier.padding(horizontal = 22.dp)
                )
            } else {
                main.importedFstekPath?.let { path ->
                    Text(
                        text = stringResource(Res.string.fstek_xml_loaded, File(path).name, main.softwareCatalog.size),
                        modifier = Modifier.padding(horizontal = 22.dp)
                    )
                }
            }
            state.fstekImportError?.let { error ->
                Text(
                    text = error,
                    color = ErrorColor,
                    modifier = Modifier.padding(horizontal = 22.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp),
                text = stringResource(Res.string.dm_settings_title),
                style = MaterialTheme.typography.titleLarge
            )

            DmSettingsField(
                label = stringResource(Res.string.dm_url_label),
                value = settings.dmUrl,
                onValueChange = { neuralNetwork.updateDmUrl(it) },
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)
            )

            DmSettingsField(
                label = stringResource(Res.string.dm_api_key_label),
                value = settings.dmApiKey,
                isApiField = true,
                onValueChange = { neuralNetwork.updateDmApiKey(it) },
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)
            )

            Text(
                text = stringResource(Res.string.dm_model_warning),
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = WarningColor
            )
            DmModelSelectionField(
                label = stringResource(Res.string.dm_model_label),
                value = settings.dmModel,
                options = settings.availableDmModels,
                isLoading = settings.isDmModelsLoading,
                onValueChange = { neuralNetwork.updateDmModel(it) },
                onExpanded = {neuralNetwork.fetchDmModels()},
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)
            )

            Column(modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)) {
                Text(
                    stringResource(Res.string.dm_model_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                DmConfidenceSlider(
                    value = settings.dmConfidenceThreshold,
                    onValueChange = { neuralNetwork.updateDmConfidenceThreshold(it) },
                    onValueChangeFinished = { neuralNetwork.saveDmSettings() },
                    modifier = Modifier.padding(top = 12.dp)
                )
                DmAdvancedSettings(
                    targetBatchSize = settings.dmTargetBatchSize,
                    onTargetBatchSizeChange = { neuralNetwork.updateDmTargetBatchSize(it) },
                    onValueChangeFinished = { neuralNetwork.saveDmSettings() },
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val statusText = when (settings.dmConnectionStatus) {
                    DmConnectionStatus.None -> ""
                    DmConnectionStatus.Connecting -> stringResource(Res.string.connecting_status)
                    DmConnectionStatus.Connected -> stringResource(Res.string.connection_success)
                    DmConnectionStatus.Failed -> stringResource(Res.string.connection_failed)
                }
                val statusColor = when (settings.dmConnectionStatus) {
                    DmConnectionStatus.Connected -> StatusSuccess
                    DmConnectionStatus.Failed -> ErrorColor
                    else -> PrimaryTextColor
                }
                Text(
                    text = statusText,
                    color = statusColor,
                    style = MaterialTheme.typography.bodyMedium
                )

                Button(
                    onClick = { neuralNetwork.checkDmConnection() },
                    enabled = settings.dmUrl.isNotBlank() && settings.dmModel.isNotBlank() && settings.dmConnectionStatus != DmConnectionStatus.Connecting
                ) {
                    Text(stringResource(Res.string.connect_button))
                }
            }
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
                        Language.English -> "ENGLISH"
                        Language.Russian -> "РУССКИЙ"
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
                        text = if (main.isDarkMode) "DARK" else "LIGHT",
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
                                Language.English -> "ENGLISH"
                                Language.Russian -> "РУССКИЙ"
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

            val isImportAvailable = (state.filePath.isNotBlank() || state.isProvidedAtlasDateSelected)
            Button(
                onClick = { viewModel.importAtlasData() },
                enabled = isImportAvailable
            ) {
                Text(stringResource(Res.string.import_button))
            }
        }
    }
}

@Composable
private fun FileSelectionField(
    filePath: String,
    onClick: () -> Unit,
    isFileError: Boolean,
    isEnabled: Boolean,
    modifier: Modifier = Modifier
){
    val contentColor = when {
        isFileError -> OnErrorColor
        !isEnabled -> InputFieldDisabledText
        else -> OnBackgroundColor
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp, max = 80.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(InputFieldBackground)
            .clickable(
                enabled = true,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            modifier = Modifier.padding(horizontal = 8.dp),
            text = filePath.takeUnless{it.isBlank()} ?: stringResource(Res.string.select_yaml_file_placeholder),
            color = contentColor
        )
        Icon(
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .size(24.dp),
            painter = painterResource(Res.drawable.ic_floder),
            tint = contentColor,
            contentDescription = stringResource(Res.string.select_yaml_file_content_desc)
        )

    }
}

fun openFilePicker(
    title: String? = null,
    extension: String = ".yaml"
): String? {
    val resolvedTitle = title ?: runBlocking { getString(Res.string.select_yaml_file_dialog_title) }
    val window = Frame(resolvedTitle)
    val dialog = FileDialog(window, resolvedTitle, FileDialog.LOAD)
    return try {
        window.setSize(800, 600)
        window.setLocationRelativeTo(null)
        dialog.setFilenameFilter { _, name -> name.endsWith(extension, ignoreCase = true) }
        dialog.isVisible = true
        dialog.file?.let { File(dialog.directory, it).absolutePath }
    } finally {
        dialog.dispose()
        window.dispose()
    }
}

@Composable
private fun DmSettingsField(
    label: String,
    value: String,
    isApiField: Boolean = false,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val showText = !isApiField || isFocused
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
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
            unfocusedBorderColor = TransparentColor
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DmModelSelectionField(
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
