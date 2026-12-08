package com.pobedie.attackgraph.core.entity

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class FstekAiVulnerability(
    val identifier: String,
    val name: String,
    val description: String,
    val software: List<VulnerableSoftware>,
    val state: VulnerabilityState?,
    val klass: VulnerabilityClass?,
    val cvss: Cvss?,
)

@Serializable
data class VulnerableSoftware(
    val name: String,
    val vendor: String,
    val version: String,
    val platform: String,
    val os: String,
    val type: List<String> // with "ПО для разработки ИИ" removed
)

data class VulnerabilityTechniqueSuggestion(
    val techniqueId: String,
    val techniqueName: String,
    val confidence: Float
)

internal fun VulnerableSoftware.productKey() = name.trim().lowercase() to vendor.trim().lowercase()

internal fun VulnerableSoftware.variantKey() = Triple(os, platform, version)

internal fun VulnerableSoftware.isOperatingSystem(): Boolean = type.any {
    val label = it.trim()
    label.equals("Operating system", ignoreCase = true) ||
        label.equals("Операционная система", ignoreCase = true)
}

internal fun VulnerableSoftware.operatingSystems() =
    os.split(',').map(String::trim).filter(String::isNotEmpty).ifEmpty { listOf("") }

internal fun String.isCompatibleWithHostOperatingSystem(hostOperatingSystem: String): Boolean =
    isBlank() || equals(hostOperatingSystem.trim(), ignoreCase = true)

internal fun indexSoftwareVulnerabilities(vulnerabilities: List<FstekAiVulnerability>) =
    buildMap {
        for (vulnerability in vulnerabilities) {
            for (software in vulnerability.software) {
                for (os in software.operatingSystems()) {
                    val variant = software.copy(os = os)
                    val records = getOrPut(variant.productKey() to variant.variantKey()) {
                        linkedMapOf<String, FstekAiVulnerability>()
                    }
                    records.putIfAbsent(vulnerability.identifier, vulnerability)
                }
            }
        }
    }.mapValues { (_, records) -> records.values.toList() }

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

@Serializable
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
