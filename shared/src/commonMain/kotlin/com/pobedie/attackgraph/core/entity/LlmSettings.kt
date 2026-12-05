package com.pobedie.attackgraph.core.entity

internal data class LlmSettings(
    val useDecisionModelConnection: Boolean = true,
    val customUrl: String = "",
    val customApiKey: String = "",
    val model: String = "",
)
