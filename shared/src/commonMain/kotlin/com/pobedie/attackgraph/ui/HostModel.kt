package com.pobedie.attackgraph.ui

import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.host_name_format
import com.pobedie.attackgraph.core.entity.Host
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import java.util.UUID

internal class HostModel(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<WorkflowState>,
) {
    fun nextHost() {
        state.updateMain {
            if (it.currentHostIndex < it.hosts.size - 1) {
                val nextIndex = it.currentHostIndex + 1
                it.copy(
                    currentHostIndex = nextIndex,
                )
            } else {
                it
            }
        }
    }

    fun previousHost() {
        state.updateMain {
            if (it.currentHostIndex > 0) {
                val prevIndex = it.currentHostIndex - 1
                it.copy(
                    currentHostIndex = prevIndex,
                )
            } else {
                it
            }
        }
    }

    fun addHost() {
        scope.launch {
            val newIndex = state.value.main.hosts.size + 1
            val newHostName = getString(Res.string.host_name_format, newIndex)
            state.updateMain {
                val newHosts = it.hosts.toMutableList()
                newHosts.add(
                    Host(
                        newHostName,
                        UUID.randomUUID().toString(),
                        emptyList()
                    )
                )
                it.copy(
                    hosts = newHosts,
                    currentHostIndex = newHosts.size - 1,
                )
            }
        }
    }

    fun deleteHost(hostId: String) {
        state.updateMain { state ->
            if (state.hosts.size <= 1) return@updateMain state // Keep at least one host

            val newHosts = state.hosts.filter { it.id != hostId }
            val newIndex = if (state.currentHostIndex >= newHosts.size) {
                newHosts.size - 1
            } else {
                state.currentHostIndex
            }

            state.copy(
                hosts = newHosts,
                currentHostIndex = newIndex,
            )
        }
    }

    fun updateHostName(hostId: String, newName: String) {
        state.updateMain { state ->
            val newHosts = state.hosts.map {
                if (it.id == hostId) it.copy(name = newName) else it
            }
            state.copy(hosts = newHosts)
        }
    }
}
