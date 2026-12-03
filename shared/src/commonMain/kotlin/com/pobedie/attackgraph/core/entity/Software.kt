package com.pobedie.attackgraph.core.entity

import androidx.compose.runtime.Immutable

@Immutable
data class FstekAiVulnerability(
    val identifier: String,
    val name: String,
    val description: String,
    val software: List<VulnerableSoftware>,
    val state: VulnerabilityState?,
    val klass: VulnerabilityClass?,
    val cvss: Cvss?,
)

data class VulnerableSoftware(
    val name: String,
    val vendor: String,
    val version: String,
    val platform: String,
    val os: String,
    val type: List<String> // with "ПО для разработки ИИ" removed
)

enum class VulnerabilityState {
    Potential,
    ProvenBySoftwareCreator,
    ProvenByResearch,
}

enum class VulnerabilityClass {
    Code,
    Architecture,
    Multifactor
}

data class Cvss(
    val main: Float,
    val attackVector: AttackVectors,
    val attackComplexity: AttackComplexity,
    val authentication: Authentication,
    val confidentiality: CIA,
    val integrity: CIA,
    val availability: CIA,
) {
    enum class AttackVectors { Network, Local, Physical, AdjacentNetwork }
    enum class AttackComplexity { Low, Average, High }
    enum class Authentication { None, Single, Multiple }
    enum class CIA { None, Partial, Complete }
}
