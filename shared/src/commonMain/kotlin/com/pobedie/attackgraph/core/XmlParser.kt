package com.pobedie.attackgraph.core

import androidx.compose.runtime.Immutable
import attackgraph.shared.generated.resources.Res
import attackgraph.shared.generated.resources.file_not_found_error
import org.jetbrains.compose.resources.getString
import java.io.File
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants.END_ELEMENT
import javax.xml.stream.XMLStreamConstants.START_ELEMENT
import javax.xml.stream.XMLStreamReader

// Reads AI vulnerabilities from the FSTEC XML export.
suspend fun parseAiVulnerabilitiesFromXml(path: String): List<FstekAiVulnerability> {
    val file = File(path)
    if (!file.exists()) {
        val error = getString(Res.string.file_not_found_error, path)
        throw Exception(error)
    }

    val xmlFactory = XMLInputFactory.newFactory().apply {
        setProperty(XMLInputFactory.SUPPORT_DTD, false)
        setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
    }

    return file.inputStream().buffered().use { stream ->
        val reader = xmlFactory.createXMLStreamReader(stream)
        try {
            buildList {
                while (reader.hasNext()) {
                    if (reader.next() == START_ELEMENT && reader.localName == "vul") {
                        reader.readVulnerability()?.let { add(it) }
                    }
                }
            }
        } finally {
            reader.close()
        }
    }
}

private fun XMLStreamReader.readVulnerability(): FstekAiVulnerability? {
    var identifier = ""
    var name = ""
    var description = ""
    var status = ""
    var vulnerabilityClass = ""
    var cvss: Cvss? = null
    val software = mutableListOf<VulnerableSoftware>()
    val operatingSystems = linkedSetOf<String>()

    readChildren { tag ->
        when (tag) {
            "identifier" -> identifier = elementText.trim()
            "name" -> name = elementText.trim()
            "description" -> description = elementText.trim()
            "vul_status" -> status = elementText.trim()
            "vul_class" -> vulnerabilityClass = elementText.trim()
            "vulnerable_software" -> readChildren {
                if (it == "soft") software.add(readSoftware())
            }
            "environment" -> readChildren {
                if (it == "os") readChildren { field ->
                    if (field == "name") {
                        val osName = elementText.trim()
                        if (osName.isNotEmpty()) operatingSystems.add(osName)
                    }
                }
            }
            "cvss" -> readChildren {
                if (it == "vector" && cvss == null) cvss = readCvss()
            }
        }
    }

    if (identifier.isEmpty() || software.none { AI_SOFTWARE_TYPE in it.type }) return null

    val os = operatingSystems.joinToString()
    return FstekAiVulnerability(
        identifier = identifier,
        name = name,
        description = description,
        software = software.map { it.copy(os = os, type = it.type.filterNot(AI_SOFTWARE_TYPE::equals)) },
        state = when (status.lowercase()) {
            "потенциальная уязвимость" -> VulnerabilityState.Potential
            "подтверждена производителем" -> VulnerabilityState.ProvenBySoftwareCreator
            "подтверждена в ходе исследований" -> VulnerabilityState.ProvenByResearch
            else -> null
        },
        klass = when (vulnerabilityClass.lowercase()) {
            "уязвимость кода" -> VulnerabilityClass.Code
            "уязвимость архитектуры" -> VulnerabilityClass.Architecture
            "уязвимость многофакторная" -> VulnerabilityClass.Multifactor
            else -> null
        },
        cvss = cvss,
    )
}

private fun XMLStreamReader.readSoftware(): VulnerableSoftware {
    var name = ""
    var vendor = ""
    var version = ""
    var platform = ""
    val types = mutableListOf<String>()

    readChildren { tag ->
        when (tag) {
            "name" -> name = elementText.trim()
            "vendor" -> vendor = elementText.trim()
            "version" -> version = elementText.trim()
            "platform" -> platform = elementText.trim()
            "types" -> readChildren {
                if (it == "type") types.add(elementText.trim())
            }
        }
    }

    return VulnerableSoftware(name, vendor, version, platform, os = "", type = types)
}

private fun XMLStreamReader.readCvss(): Cvss? {
    val score = getAttributeValue(null, "score")?.trim()?.toFloatOrNull()
    val vector = elementText.trim().removeSurrounding("(", ")").removePrefix("CVSS:2.0/")
    if (score == null || score !in 0f..10f) return null

    val metrics = vector.split('/').associate { it.substringBefore(':') to it.substringAfter(':', "") }
    return Cvss(
        main = score,
        attackVector = when (metrics["AV"]) {
            "N" -> Cvss.AttackVectors.Network
            "A" -> Cvss.AttackVectors.AdjacentNetwork
            "L" -> Cvss.AttackVectors.Local
            else -> return null
        },
        attackComplexity = when (metrics["AC"]) {
            "L" -> Cvss.AttackComplexity.Low
            "M" -> Cvss.AttackComplexity.Average
            "H" -> Cvss.AttackComplexity.High
            else -> return null
        },
        authentication = when (metrics["Au"]) {
            "N" -> Cvss.Authentication.None
            "S" -> Cvss.Authentication.Single
            "M" -> Cvss.Authentication.Multiple
            else -> return null
        },
        confidentiality = readCvssImpact(metrics["C"]) ?: return null,
        integrity = readCvssImpact(metrics["I"]) ?: return null,
        availability = readCvssImpact(metrics["A"]) ?: return null,
    )
}

private fun readCvssImpact(value: String?): Cvss.CIA? = when (value) {
    "N" -> Cvss.CIA.None
    "P" -> Cvss.CIA.Partial
    "C" -> Cvss.CIA.Complete
    else -> null
}

// Called on a start tag. A handled child leaves the reader on its closing tag.
private inline fun XMLStreamReader.readChildren(readChild: (String) -> Unit) {
    while (hasNext()) {
        when (next()) {
            START_ELEMENT -> {
                readChild(localName)
                if (eventType == START_ELEMENT) skipElement()
            }
            END_ELEMENT -> return
        }
    }
}

private fun XMLStreamReader.skipElement() {
    var depth = 1
    while (depth > 0 && hasNext()) {
        when (next()) {
            START_ELEMENT -> depth++
            END_ELEMENT -> depth--
        }
    }
}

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

enum class VulnerabilityState{
    Potential,
    ProvenBySoftwareCreator,
    ProvenByResearch,
}

enum class VulnerabilityClass{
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


private const val AI_SOFTWARE_TYPE = "ПО для разработки ИИ"
