package com.pobedie.attackgraph.ui.stages.foundvulnerabilities

import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.dm_error_cancel
import attackgraph.shared.generated.resources.found_vulnerabilities_continue
import attackgraph.shared.generated.resources.found_vulnerabilities_no_description
import attackgraph.shared.generated.resources.found_vulnerabilities_no_hosts
import attackgraph.shared.generated.resources.found_vulnerabilities_none
import attackgraph.shared.generated.resources.found_vulnerabilities_title
import attackgraph.shared.generated.resources.manual_mode_active
import attackgraph.shared.generated.resources.software_none_assigned
import attackgraph.shared.generated.resources.vulnerability_class_architecture
import attackgraph.shared.generated.resources.vulnerability_class_code
import attackgraph.shared.generated.resources.vulnerability_class_multifactor
import attackgraph.shared.generated.resources.vulnerability_cvss_details
import attackgraph.shared.generated.resources.vulnerability_state_potential
import attackgraph.shared.generated.resources.vulnerability_state_research
import attackgraph.shared.generated.resources.vulnerability_state_vendor
import attackgraph.shared.generated.resources.vulnerability_mapping_button
import attackgraph.shared.generated.resources.vulnerability_mapping_configure
import attackgraph.shared.generated.resources.vulnerability_mapping_confirm
import attackgraph.shared.generated.resources.vulnerability_mapping_failed
import attackgraph.shared.generated.resources.vulnerability_mapping_in_progress
import attackgraph.shared.generated.resources.vulnerability_mapping_preparing_keywords
import attackgraph.shared.generated.resources.vulnerability_mapping_start
import attackgraph.shared.generated.resources.vulnerability_suggested_technique
import attackgraph.shared.generated.resources.vulnerability_suggested_techniques_title
import attackgraph.shared.generated.resources.vulnerability_suggested_techniques_empty
import com.pobedie.attackgraph.core.entity.Cvss
import com.pobedie.attackgraph.core.entity.FstekAiVulnerability
import com.pobedie.attackgraph.core.entity.VulnerabilityClass
import com.pobedie.attackgraph.core.entity.VulnerabilityState
import com.pobedie.attackgraph.core.entity.VulnerabilityTechniqueSuggestion
import com.pobedie.attackgraph.core.entity.indexSoftwareVulnerabilities
import com.pobedie.attackgraph.core.entity.productKey
import com.pobedie.attackgraph.core.entity.variantKey
import com.pobedie.attackgraph.network.decisionApiEndpoint
import com.pobedie.attackgraph.ui.stages.systemconfiguration.softwareName
import com.pobedie.attackgraph.ui.FoundVulnerabilitiesViewState
import com.pobedie.attackgraph.ui.MainViewState
import com.pobedie.attackgraph.ui.NeuralNetworkState
import com.pobedie.attackgraph.ui.MappingProgress
import com.pobedie.attackgraph.ui.theme.HostItemSelectionBackground
import com.pobedie.attackgraph.ui.theme.PrimaryTextColor
import com.pobedie.attackgraph.ui.theme.SecondaryTextColor
import org.jetbrains.compose.resources.stringResource

@Composable
private fun MappingProgressOverlay(state: FoundVulnerabilitiesViewState, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(Res.string.vulnerability_mapping_button)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                MappingProgressBar(
                    label = stringResource(Res.string.vulnerability_mapping_preparing_keywords),
                    progress = state.keywordProgress,
                    isIndeterminate = state.keywordProgress == null,
                )
                MappingProgressBar(
                    label = stringResource(Res.string.vulnerability_mapping_in_progress),
                    progress = state.mappingProgress,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(Res.string.dm_error_cancel))
            }
        },
    )
}

@Composable
private fun MappingProgressBar(label: String, progress: MappingProgress?, isIndeterminate: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label)
            if (progress != null) Text("${progress.completed} / ${progress.total}")
        }
        if (isIndeterminate) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(
                progress = { progress?.fraction ?: 0f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun FoundVulnerabilities(
    viewModel: FoundVulnerabilitiesViewModel,
    state: FoundVulnerabilitiesViewState,
    main: MainViewState,
    settings: NeuralNetworkState,
    onContinue: () -> Unit,
) {
    val vulnerabilityIndex = remember(main.importedVulnerabilities) {
        indexSoftwareVulnerabilities(main.importedVulnerabilities)
    }
    val hostScroll = rememberLazyListState()
    val hasVulnerabilities = main.hosts.any { host ->
        host.software.any { software -> vulnerabilityIndex.containsKey(software.productKey() to software.variantKey()) }
    }
    var endpointsToConfirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    endpointsToConfirm?.let { (dmEndpoint, llmEndpoint) ->
        AlertDialog(
            onDismissRequest = { endpointsToConfirm = null },
            title = { Text(stringResource(Res.string.vulnerability_mapping_button)) },
            text = { Text(stringResource(Res.string.vulnerability_mapping_confirm)) },
            confirmButton = {
                Button(onClick = {
                    endpointsToConfirm = null
                    viewModel.mapVulnerabilitiesToTechniques(dmEndpoint, llmEndpoint)
                }) {
                    Text(stringResource(Res.string.vulnerability_mapping_start))
                }
            },
            dismissButton = {
                TextButton(onClick = { endpointsToConfirm = null }) {
                    Text(stringResource(Res.string.dm_error_cancel))
                }
            }
        )
    }

    if (state.isVulnerabilityMappingInProgress) {
        MappingProgressOverlay(state, onCancel = viewModel::cancelMapping)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(Res.string.found_vulnerabilities_title),
            style = MaterialTheme.typography.titleLarge,
            color = PrimaryTextColor,
            modifier = Modifier.semantics { heading() }
        )

        if (hasVulnerabilities) {
            Button(
                onClick = {
                    endpointsToConfirm = decisionApiEndpoint(settings.dmUrl, "systemone") to
                        decisionApiEndpoint(settings.llmUrl, "chat/completions")
                },
                enabled = !main.isInManualMode && settings.isVulnerabilityMappingConfigured && !state.isVulnerabilityMappingInProgress
            ) {
                Text(stringResource(Res.string.vulnerability_mapping_button))
            }
            if (main.isInManualMode) {
                Text(stringResource(Res.string.manual_mode_active), color = SecondaryTextColor)
            } else if (!settings.isVulnerabilityMappingConfigured) {
                Text(stringResource(Res.string.vulnerability_mapping_configure), color = SecondaryTextColor)
            }
            if (state.vulnerabilityMappingFailed) {
                Text(
                    stringResource(Res.string.vulnerability_mapping_failed),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        LazyRow(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = hostScroll,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (main.hosts.isEmpty()) {
                item { Text(stringResource(Res.string.found_vulnerabilities_no_hosts), color = SecondaryTextColor) }
            }
            items(main.hosts, key = { it.id }) { host ->
                Column(
                    modifier = Modifier.width(340.dp).fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(HostItemSelectionBackground)
                ) {
                    Text(
                        text = host.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = PrimaryTextColor,
                        modifier = Modifier.padding(16.dp).semantics { heading() }
                    )
                    HorizontalDivider()
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        if (host.software.isEmpty()) {
                            item { Text(stringResource(Res.string.software_none_assigned), color = SecondaryTextColor) }
                        }
                        host.software.forEachIndexed { index, software ->
                            if (index > 0) item { HorizontalDivider() }
                            item {
                                Column(Modifier.padding(vertical = 12.dp)) {
                                    Text(
                                        text = softwareName(software),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = PrimaryTextColor,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    val details = listOf(software.vendor, software.os, software.platform)
                                        .filter(String::isNotBlank)
                                    if (details.isNotEmpty()) {
                                        Text(
                                            text = details.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryTextColor
                                        )
                                    }
                                }
                            }
                            val vulnerabilities = vulnerabilityIndex[software.productKey() to software.variantKey()].orEmpty()
                            if (vulnerabilities.isEmpty()) {
                                item {
                                    Text(
                                        text = stringResource(Res.string.found_vulnerabilities_none),
                                        color = SecondaryTextColor,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(start = 12.dp, bottom = 12.dp)
                                    )
                                }
                            }
                            items(vulnerabilities.size) { vulnerabilityIndex ->
                                val modifier = Modifier.fillMaxWidth().padding(start = 12.dp)
                                Column(modifier) {
                                    if (vulnerabilityIndex > 0) HorizontalDivider()
                                    val vulnerability = vulnerabilities[vulnerabilityIndex]
                                    VulnerabilityDetails(
                                        vulnerability = vulnerability,
                                        suggestions = state.vulnerabilityTechniqueSuggestions[vulnerability.identifier],
                                        confidenceThreshold = settings.dmConfidenceThreshold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (hostScroll.canScrollForward || hostScroll.canScrollBackward) {
            HorizontalScrollbar(
                adapter = rememberScrollbarAdapter(hostScroll),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Button(
            onClick = onContinue,
            enabled = main.isTechniqueSelectionStageAvailable && main.hosts.isNotEmpty(),
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(stringResource(Res.string.found_vulnerabilities_continue))
        }
    }
}

@Composable
private fun VulnerabilityDetails(
    vulnerability: FstekAiVulnerability,
    suggestions: List<VulnerabilityTechniqueSuggestion>?,
    confidenceThreshold: Float
) {
    SelectionContainer {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val title = listOf(vulnerability.identifier, vulnerability.name)
                .filter(String::isNotBlank).distinct().joinToString(" · ")
            Text(title, style = MaterialTheme.typography.titleSmall, color = PrimaryTextColor)
            val status = when (vulnerability.state) {
                VulnerabilityState.Potential -> Res.string.vulnerability_state_potential
                VulnerabilityState.ProvenBySoftwareCreator -> Res.string.vulnerability_state_vendor
                VulnerabilityState.ProvenByResearch -> Res.string.vulnerability_state_research
                null -> null
            }
            val classification = when (vulnerability.klass) {
                VulnerabilityClass.Code -> Res.string.vulnerability_class_code
                VulnerabilityClass.Architecture -> Res.string.vulnerability_class_architecture
                VulnerabilityClass.Multifactor -> Res.string.vulnerability_class_multifactor
                null -> null
            }
            val metadata = listOfNotNull(status, classification).map { stringResource(it) }
            if (metadata.isNotEmpty()) {
                Text(metadata.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = SecondaryTextColor)
            }
            vulnerability.cvss?.let {
                Text(
                    text = stringResource(Res.string.vulnerability_cvss_details, it.main.toString(), it.vector()),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryTextColor
                )
            }
            Text(
                text = vulnerability.description.ifBlank { stringResource(Res.string.found_vulnerabilities_no_description) },
                style = MaterialTheme.typography.bodyMedium,
                color = PrimaryTextColor
            )
            if (suggestions != null) {
                val visibleSuggestions = suggestions.filter { it.confidence > confidenceThreshold }
                Text(
                    text = stringResource(Res.string.vulnerability_suggested_techniques_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = PrimaryTextColor
                )
                if (visibleSuggestions.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.vulnerability_suggested_techniques_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryTextColor
                    )
                }
                visibleSuggestions.forEach { suggestion ->
                    Text(
                        text = stringResource(
                            Res.string.vulnerability_suggested_technique,
                            suggestion.techniqueId,
                            suggestion.techniqueName,
                            suggestion.confidence.toString()
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryTextColor
                    )
                }
            }
        }
    }
}

private fun Cvss.vector(): String {
    val av = when (attackVector) {
        Cvss.AttackVectors.Network -> "N"
        Cvss.AttackVectors.AdjacentNetwork -> "A"
        Cvss.AttackVectors.Local -> "L"
        Cvss.AttackVectors.Physical -> "P"
    }
    val ac = when (attackComplexity) {
        Cvss.AttackComplexity.Low -> "L"
        Cvss.AttackComplexity.Average -> "M"
        Cvss.AttackComplexity.High -> "H"
    }
    val au = when (authentication) {
        Cvss.Authentication.None -> "N"
        Cvss.Authentication.Single -> "S"
        Cvss.Authentication.Multiple -> "M"
    }
    return "AV:$av/AC:$ac/Au:$au/C:${confidentiality.code}/I:${integrity.code}/A:${availability.code}"
}

private val Cvss.CIA.code: String
    get() = when (this) {
        Cvss.CIA.None -> "N"
        Cvss.CIA.Partial -> "P"
        Cvss.CIA.Complete -> "C"
    }
