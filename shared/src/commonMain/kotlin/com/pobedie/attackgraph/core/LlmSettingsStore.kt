package com.pobedie.attackgraph.core

import com.pobedie.attackgraph.core.entity.LlmSettings
import com.pobedie.attackgraph.settings.UserSettingsDb

internal class LlmSettingsStore(database: UserSettingsDb) {
    private val queries = database.llm_settingsQueries.also { it.ensureLlmSettingsTable() }

    fun load(): LlmSettings {
        val saved = queries.getLlmSettings().executeAsOneOrNull() ?: return LlmSettings()
        return LlmSettings(
            useDecisionModelConnection = saved.use_decision_model_connection == 1L,
            customUrl = saved.custom_url,
            customApiKey = saved.custom_api_key,
            model = saved.model,
        )
    }

    fun save(settings: LlmSettings) {
        queries.saveLlmSettings(
            use_decision_model_connection = if (settings.useDecisionModelConnection) 1L else 0L,
            custom_url = settings.customUrl,
            custom_api_key = settings.customApiKey,
            model = settings.model,
        )
    }
}
