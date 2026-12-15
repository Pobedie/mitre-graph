package com.pobedie.attackgraph.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pobedie.attackgraph.ui.theme.AttackGraphTheme
import com.pobedie.attackgraph.ui.theme.MainBackground
import com.pobedie.attackgraph.ui.theme.StageBarBackground
import com.pobedie.attackgraph.ui.stages.graph.AttackGraph
import com.pobedie.attackgraph.ui.stages.foundvulnerabilities.FoundVulnerabilities
import com.pobedie.attackgraph.ui.stages.importdata.ImportStage
import com.pobedie.attackgraph.ui.stages.systemconfiguration.SystemConfiguration
import com.pobedie.attackgraph.ui.stages.techniqueselection.TechniqueSelection
import com.pobedie.attackgraph.ui.components.DmErrorDialog
import com.pobedie.attackgraph.ui.components.Console
import com.pobedie.attackgraph.ui.components.StageArrow
import com.pobedie.attackgraph.ui.components.StageButton
import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.build_attack_vectors_button
import attackgraph.shared.generated.resources.build_attack_vectors_hint
import attackgraph.shared.generated.resources.dm_error_cancel
import attackgraph.shared.generated.resources.firewall_mapping_hint
import attackgraph.shared.generated.resources.firewall_mapping_title
import attackgraph.shared.generated.resources.found_vulnerabilities_hint
import attackgraph.shared.generated.resources.found_vulnerabilities_title
import attackgraph.shared.generated.resources.import_hint
import attackgraph.shared.generated.resources.import_tab
import attackgraph.shared.generated.resources.manual_mode_confirmation
import attackgraph.shared.generated.resources.manual_mode_continue
import attackgraph.shared.generated.resources.possible_attack_vectors_button
import attackgraph.shared.generated.resources.possible_attack_vectors_hint
import attackgraph.shared.generated.resources.select_techniques_button
import attackgraph.shared.generated.resources.select_techniques_hint
import attackgraph.shared.generated.resources.system_configuration_hint
import attackgraph.shared.generated.resources.system_configuration_title
import com.pobedie.attackgraph.ui.stages.firewallmapping.FirewallMapping
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource


@Composable
fun MainScreen(viewModel: MainViewModel) {
    val snapshot by viewModel.state.collectAsStateWithLifecycle()
    AttackGraphTheme(darkTheme = snapshot.main.isDarkMode) {
        MainContent(viewModel, snapshot)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun MainContent(viewModel: MainViewModel, snapshot: WorkflowState) {
    val state = snapshot.main

    Column(
        modifier = Modifier
            .background(MainBackground)
            .fillMaxSize(),
    ) {
        val scrollState = rememberLazyListState()
        val coroutineScope = rememberCoroutineScope()
        LazyRow(
            state = scrollState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 80.dp)
                .background(StageBarBackground)
                // by default to scroll horizontaly you need to use Shift+MouseWheel which is a bad UX in this case
                .onPointerEvent(PointerEventType.Scroll) {
                    val delta = it.changes.first().scrollDelta
                    coroutineScope.launch {
                        scrollState.scrollBy(delta.y * 40f)
                    }
                },

            verticalAlignment = Alignment.Bottom
        ) {
            item {
                StageButton(
                    onClick = viewModel::switchToImportStage,
                    buttonText = stringResource(Res.string.import_tab),
                    hintText = stringResource(Res.string.import_hint),
                    isHighlighted = state.stage == Stage.Import,
                    isEnabled = true
                )
            }
            StageArrow()
            item {
                StageButton(
                    onClick = viewModel::switchToSystemConfigurationStage,
                    buttonText = stringResource(Res.string.system_configuration_title),
                    hintText = stringResource(Res.string.system_configuration_hint),
                    isHighlighted = state.stage == Stage.SystemConfiguration,
                    isEnabled = state.isSystemConfigurationStageAvailable
                )
            }
            StageArrow()
            item {
                StageButton(
                    onClick = viewModel::switchToFoundVulnerabilitiesStage,
                    buttonText = stringResource(Res.string.found_vulnerabilities_title),
                    hintText = stringResource(Res.string.found_vulnerabilities_hint),
                    isHighlighted = state.stage == Stage.FoundVulnerabilities,
                    isEnabled = state.isFoundVulnerabilitiesStageAvailable
                )
            }
            StageArrow()
            item {
                StageButton(
                    onClick = {
                        viewModel.techniqueSelection.switchToTechniqueSelectionStage()
                    },
                    buttonText = stringResource(Res.string.select_techniques_button),
                    hintText = stringResource(Res.string.select_techniques_hint),
                    isHighlighted = state.stage == Stage.TechniqueSelection,
                    isEnabled = state.isTechniqueSelectionStageAvailable
                )
            }
            StageArrow()
            item {
                StageButton(
                    onClick = {
                        viewModel.firewallMapping.switchToFirewallMappingStage()
                    },
                    buttonText = stringResource(Res.string.firewall_mapping_title),
                    hintText = stringResource(Res.string.firewall_mapping_hint),
                    isHighlighted = state.stage == Stage.FirewallMapping,
                    isEnabled = state.isFirewallMappingStageAvailable
                )
            }
            StageArrow()
            item {
                StageButton(
                    onClick = {
                        viewModel.graphBuilding.switchToAttackVectorBuildingStage()
                    },
                    buttonText = stringResource(Res.string.build_attack_vectors_button),
                    hintText = stringResource(Res.string.build_attack_vectors_hint),
                    isHighlighted = state.stage == Stage.AttackVectorsBuilding,
                    isEnabled = state.isAttackVectorMappingStageAvailable
                )
            }
            StageArrow()
            item {
                StageButton(
                    onClick = {
                        viewModel.possibleAttackVectors.switchToPossibleAttackVectors()
                    },
                    buttonText = stringResource(Res.string.possible_attack_vectors_button),
                    hintText = stringResource(Res.string.possible_attack_vectors_hint),
                    isHighlighted = state.stage == Stage.PossibleAttackVectors,
                    isEnabled = state.isPossibleAttackVectorsStageAvailable
                )
            }

        }

        Box(
            modifier = Modifier
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when (state.stage) {
                Stage.Import -> ImportStage(
                    viewModel = viewModel.importStage,
                    state = snapshot.importStage,
                    isVulnerabilityMappingInProgress = snapshot.vulnerabilityMapping.isVulnerabilityMappingInProgress,
                    main = state,
                    settings = snapshot.neuralNetwork,
                    neuralNetwork = viewModel.neuralNetwork,
                    onToggleTheme = viewModel::toggleTheme,
                    onLanguageChanged = viewModel::changeLanguage,
                )
                Stage.SystemConfiguration -> SystemConfiguration(
                    viewModel = viewModel.systemConfiguration,
                    state = SystemConfigurationViewState(
                        state.hosts, state.currentHostIndex, state.softwareCatalog,
                        state.isFoundVulnerabilitiesStageAvailable,
                    ),
                    hosts = viewModel.hosts,
                    onContinue = viewModel::switchToFoundVulnerabilitiesStage,
                )
                Stage.FoundVulnerabilities -> FoundVulnerabilities(
                    viewModel = viewModel.vulnerabilityMapping,
                    state = snapshot.vulnerabilityMapping,
                    main = state,
                    settings = snapshot.neuralNetwork,
                    onContinue = viewModel.techniqueSelection::switchToTechniqueSelectionStage,
                )
                Stage.TechniqueSelection -> TechniqueSelection(
                    viewModel = viewModel.techniqueSelection,
                    state = snapshot.techniqueSelection,
                    main = state,
                    hosts = viewModel.hosts,
                    onBuildGraph = viewModel.graphBuilding::switchToAttackVectorBuildingStage,
                )
                Stage.FirewallMapping -> FirewallMapping(
                    viewModel = viewModel.firewallMapping,
                    state = FirewallMappingViewState(
                        state.hosts, state.techniques, state.firewallRules, state.selectedNode, state.selectedEdge,
                    ),
                )
                Stage.AttackVectorsBuilding,
                Stage.EdgeValueCalculation,
                Stage.PossibleAttackVectors -> {
                    val suggestions = snapshot.vulnerabilityMapping.vulnerabilityTechniqueSuggestions
                    val confidenceThreshold = snapshot.neuralNetwork.dmConfidenceThreshold
                    val mappedSoftware = remember(
                        state.isInManualMode, state.nodes, state.hosts, state.importedVulnerabilities,
                        suggestions, confidenceThreshold,
                    ) {
                        if (state.isInManualMode) emptyMap()
                        else mappedGraphSoftware(
                            state.nodes, state.hosts, state.importedVulnerabilities, suggestions, confidenceThreshold,
                        )
                    }
                    val graph = state.graphDisplayState(mappedSoftware)
                    val isResultsStage = state.stage == Stage.PossibleAttackVectors
                    AttackGraph(
                        actions = if (isResultsStage) viewModel.possibleAttackVectors.actions else viewModel.graphBuilding.actions,
                        graphState = if (isResultsStage) {
                            PossibleAttackVectorsViewState(graph)
                        } else {
                            GraphBuildingViewState(graph, state.stage)
                        },
                    )
                }
            }

            Console(
                text = state.consoleText,
                freezeDisplay = state.isConsoleFrozen,
                onTimeout = { viewModel.clearConsole() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }
    }
    if (snapshot.importStage.needsManualModeConfirmation) {
        val dismiss = { viewModel.importStage.answerManualModeConfirmation(false) }
        AlertDialog(
            onDismissRequest = dismiss,
            text = { Text(stringResource(Res.string.manual_mode_confirmation)) },
            confirmButton = {
                TextButton(onClick = { viewModel.importStage.answerManualModeConfirmation(true) }) {
                    Text(stringResource(Res.string.manual_mode_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = dismiss) {
                    Text(stringResource(Res.string.dm_error_cancel))
                }
            },
        )
    }
    snapshot.neuralNetwork.dmRequestError?.let { error ->
        DmErrorDialog(
            error = error,
            onRetry = viewModel.neuralNetwork::retryDmRequest,
            onDismiss = viewModel.neuralNetwork::dismissDmRequestError
        )
    }

}
