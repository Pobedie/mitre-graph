package com.pobedie.attackgraph.ui

import com.pobedie.attackgraph.core.MainRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal class MitigationModel(
    private val scope: CoroutineScope,
    private val mainRepository: MainRepository,
    private val state: MutableStateFlow<WorkflowState>,
) {
    fun toggleMitigationRelevance(mitigation: String) {
        state.updateMain {
            val newMitigations = it.mitigations.map {
                if (it.id == mitigation) it.copy(isRelevant = !it.isRelevant) else it
            }
            it.copy( mitigations = newMitigations )
        }
    }

    fun fetchMitigations() {
        scope.launch {
            val mitigations = mainRepository.getAllMitigations()
            state.updateMain { it.copy(mitigations = mitigations) }
        }
    }
}
