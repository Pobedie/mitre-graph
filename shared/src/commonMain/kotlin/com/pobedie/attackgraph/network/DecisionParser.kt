package com.pobedie.attackgraph.network

import kotlinx.serialization.json.Json

internal const val TECHNIQUE_CLASSIFICATION_QUESTION_ID = "technique_classification"

object DecisionParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(
        input: String,
        techniqueIds: Set<String>
    ): List<TechniqueScore> {
        val response = json.decodeFromString<DmResponse>(input)
        val answer = requireNotNull(response.answers[TECHNIQUE_CLASSIFICATION_QUESTION_ID]) {
            "Decision response is missing the $TECHNIQUE_CLASSIFICATION_QUESTION_ID answer"
        }
        val probabilities = if (answer.probabilities.isNotEmpty()) {
            answer.probabilities
        } else {
            val choice = requireNotNull(answer.choice) { "Decision response has no probabilities or choice" }
            val confidence = requireNotNull(answer.confidence) { "Decision response has no confidence" }
            mapOf(choice to confidence)
        }
        return probabilities.mapNotNull { (techniqueId, confidence) ->
            require(confidence.isFinite() && confidence in 0f..1f) {
                "Invalid decision confidence: $confidence"
            }
            if (techniqueId in techniqueIds) {
                TechniqueScore(techniqueId, confidence)
            } else {
                null
            }
        }
    }
}
