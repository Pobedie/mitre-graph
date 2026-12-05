package com.pobedie.attackgraph.ui.stages.systemconfiguration

import com.pobedie.attackgraph.core.entity.VulnerableSoftware
import com.pobedie.attackgraph.ui.WorkflowState
import com.pobedie.attackgraph.ui.updateMain
import kotlinx.coroutines.flow.MutableStateFlow

internal class SystemConfigurationViewModel(private val state: MutableStateFlow<WorkflowState>) {
    fun assignSoftwareToHost(hostId: String, software: VulnerableSoftware) {
        state.updateMain { state ->
            state.copy(hosts = state.hosts.map { host ->
                if (host.id == hostId && software !in host.software) {
                    host.copy(software = host.software + software)
                } else host
            })
        }
    }

    fun removeSoftwareFromHost(hostId: String, software: VulnerableSoftware) {
        state.updateMain { state ->
            state.copy(hosts = state.hosts.map { host ->
                if (host.id == hostId) host.copy(software = host.software - software) else host
            })
        }
    }
}
