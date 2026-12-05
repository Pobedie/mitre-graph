package com.pobedie.attackgraph.ui.stages.firewallmapping

import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.firewall_host_rule_exists_error
import com.pobedie.attackgraph.core.entity.FirewallRule
import com.pobedie.attackgraph.ui.GraphModel
import com.pobedie.attackgraph.ui.Stage
import com.pobedie.attackgraph.ui.WorkflowState
import com.pobedie.attackgraph.ui.updateMain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

internal class FirewallMappingViewModel(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<WorkflowState>,
    private val graph: GraphModel,
    private val clearConsole: () -> Unit,
    private val logToUiConsole: (String) -> Unit,
) {
    fun switchToFirewallMappingStage() {
        clearConsole()
        state.updateMain {
            it.copy(
                stage = Stage.FirewallMapping,
                selectedNode = null,
                selectedEdge = null
            )
        }
    }

    fun setFirewallConnection(
        sourceHostId: String,
        sourceTechniqueId: String?,
        targetHostId: String
    ) {

        val isHostSource = sourceTechniqueId == null
        val newRule = FirewallRule(sourceHostId, sourceTechniqueId, targetHostId)

        if (!isHostSource) {
            val hostRuleExists = state.value.main.firewallRules.any {
                it.sourceHostId == sourceHostId && it.sourceTechniqueId == null && it.targetHostId == targetHostId
            }
            if (hostRuleExists) {
                val sourceHostName = state.value.main.hosts.find { it.id == sourceHostId }?.name ?: sourceHostId
                val targetHostName = state.value.main.hosts.find { it.id == targetHostId }?.name ?: targetHostId
                scope.launch {
                    logToUiConsole(getString(Res.string.firewall_host_rule_exists_error, sourceHostName, targetHostName))
                }
                return
            }
        }

        state.updateMain { state ->
            val existingRule = state.firewallRules.find { it == newRule }
            val newRules = if (existingRule != null) {
                state.firewallRules.filter { it != existingRule }
            } else {
                val baseRules = state.firewallRules + newRule
                if (isHostSource) {
                    baseRules.filter { rule ->
                        !(rule.sourceHostId == sourceHostId && rule.sourceTechniqueId != null && rule.targetHostId == targetHostId)
                    }
                } else {
                    baseRules
                }
            }
            state.copy(firewallRules = newRules)
        }
    }

    fun clearEdgeSelection() = graph.clearEdgeSelection()
    fun clearNodeSelection() = graph.clearNodeSelection()
    fun selectSourceNode(id: String) = graph.selectSourceNode(id)
    fun selectEdge(startNode: String, endNode: String) = graph.selectEdge(startNode, endNode)
}
