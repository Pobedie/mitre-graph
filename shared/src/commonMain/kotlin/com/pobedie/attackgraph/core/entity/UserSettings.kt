package com.pobedie.attackgraph.core.entity

internal const val DEFAULT_DM_CONFIDENCE_THRESHOLD = 0.9f

data class UserSettings(
    val dmUrl: String,
    val dmApiKey: String,
    val dmModel: String,
    val dmConfidenceThreshold: Float = DEFAULT_DM_CONFIDENCE_THRESHOLD,
    val dmTargetBatchSize: Int = 5
)
