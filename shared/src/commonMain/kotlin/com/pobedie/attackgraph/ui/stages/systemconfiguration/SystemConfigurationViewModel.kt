package com.pobedie.attackgraph.ui.stages.systemconfiguration

import com.pobedie.attackgraph.core.entity.VulnerableSoftware
import com.pobedie.attackgraph.core.entity.isOperatingSystem
import com.pobedie.attackgraph.core.entity.isCompatibleWithHostOperatingSystem
import com.pobedie.attackgraph.core.entity.operatingSystems
import com.pobedie.attackgraph.ui.WorkflowState
import com.pobedie.attackgraph.ui.updateMain
import kotlinx.coroutines.flow.MutableStateFlow

internal class SystemConfigurationViewModel(private val state: MutableStateFlow<WorkflowState>) {
    fun assignSoftwareToHost(hostId: String, software: VulnerableSoftware) {
        val isOperatingSystem = software.isOperatingSystem()
        state.updateMain { state ->
            state.copy(hosts = state.hosts.map { host ->
                when {
                    host.id != hostId -> host
                    isOperatingSystem -> host.copy(
                        software = host.software.filter { assigned ->
                            !assigned.isOperatingSystem() && assigned.operatingSystems().any { os ->
                                os.isCompatibleWithHostOperatingSystem(software.name)
                            }
                        } + software
                    )
                    software in host.software -> host
                    else -> host.copy(software = host.software + software)
                }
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
