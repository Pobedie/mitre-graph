package com.pobedie.attackgraph.core

import com.pobedie.attackgraph.database.Atlas
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.pobedie.attackgraph.core.entity.AtlasYaml
import com.pobedie.attackgraph.core.entity.AttackVector
import com.pobedie.attackgraph.core.entity.Mitigation
import com.pobedie.attackgraph.core.entity.Tactic
import com.pobedie.attackgraph.core.entity.Technique
import com.pobedie.attackgraph.core.entity.UserSettings
import com.pobedie.attackgraph.core.mappers.toAttackVector
import com.pobedie.attackgraph.core.mappers.toDomainModel
import com.pobedie.attackgraph.settings.UserSettingsDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

class MainRepository(
    val atlasDatabase: Atlas,
    val settingsDatabase: UserSettingsDb
) {

    private data class State(
        val isImportSuccessful: Boolean = false
    )
    private val _state = MutableStateFlow(State())

    fun saveUserSettings(settings: UserSettings) {
        settingsDatabase.user_settingsQueries.saveUserSettings(
            dm_url = settings.dmUrl,
            dm_api_key = settings.dmApiKey,
            dm_model = settings.dmModel,
            dm_confidence_threshold = settings.dmConfidenceThreshold.toDouble(),
            dm_target_batch_size = settings.dmTargetBatchSize.toLong()
        )
    }

    fun getUserSettings(): UserSettings? {
        return settingsDatabase.user_settingsQueries.getUserSettings()
            .executeAsOneOrNull()
            ?.let {
                UserSettings(
                    dmUrl = it.dm_url,
                    dmApiKey = it.dm_api_key,
                    dmModel = it.dm_model,
                    dmConfidenceThreshold = it.dm_confidence_threshold.toFloat(),
                    dmTargetBatchSize = it.dm_target_batch_size.toInt()
                )
            }
    }

    internal fun decodeAtlas(yamlContent: String): AtlasYaml {
        val yaml = Yaml(
            configuration = YamlConfiguration(
                strictMode = false
            )
        )
        return yaml.decodeFromString(AtlasYaml.serializer(), yamlContent)
    }

    suspend fun importMitreAtlasData(yamlContent: String) = withContext(Dispatchers.IO) {
        val atlasData = decodeAtlas(yamlContent)

        val tacticPositions = atlasData.relationships["ATLAS-matrix"]?.sequences?.associate { it.target to it.position } ?: emptyMap()

        atlasDatabase.transaction {
            atlasDatabase.metadataQueries.insertOrReplaceMetadata(
                id = atlasData.collection.id,
                formatVersion = atlasData.formatVersion,
                dataVersion = atlasData.collection.version,
                name = atlasData.collection.name,
                description = atlasData.collection.description
            )

            atlasData.tactics.values.forEach { tactic ->
                atlasDatabase.tacticsQueries.insertTactic(
                    id = tactic.id,
                    name = tactic.name,
                    description = tactic.description,
                    created_date = tactic.createdDate,
                    modified_date = tactic.modifiedDate,
                    position = tacticPositions[tactic.id]?.toLong() ?: 0L
                )
            }

            atlasData.techniques.values.forEach { technique ->
                // We need to find the tactic_id. 
                // In ATLAS YAML, techniques are linked to tactics via 'achieves' relationships.
                // We'll search for 'achieves' relationship where this technique is source and target is a tactic.
                val tacticId = atlasData.relationships[technique.id]?.achieves
                    ?.firstOrNull { it.target.startsWith("AML.TA") }?.target ?: "UNKNOWN"

                atlasDatabase.techniqueQueries.insertTechnique(
                    id = technique.id,
                    name = technique.name,
                    description = technique.description,
                    created_date = technique.createdDate,
                    modified_date = technique.modifiedDate,
                    platforms = technique.platforms,
                    maturity = technique.maturity,
                    tactic_id = tacticId
                )
            }

            // Insert Mitigations
            atlasData.mitigations.values.forEach { mitigation ->
                atlasDatabase.mitigationQueries.insertMitigation(
                    id = mitigation.id,
                    name = mitigation.name,
                    description = mitigation.description,
                    created_date = mitigation.createdDate,
                    modified_date = mitigation.modifiedDate,
                    lifecycle_phases = mitigation.lifecyclePhases,
                    categories = mitigation.categories
                )
            }

            // Insert Case Studies
            atlasData.caseStudies.values.forEach { caseStudy ->
                atlasDatabase.`case-studyQueries`.insertCaseStudy(
                    id = caseStudy.id,
                    name = caseStudy.name,
                    description = caseStudy.description,
                    created_date = caseStudy.createdDate,
                    modified_date = caseStudy.modifiedDate,
                    type = caseStudy.type,
                    date = caseStudy.date
                )
            }

            atlasData.relationships.values.forEach { group ->
                group.mitigates.forEach { rel ->
                    val tacticId = rel.tactic.takeIf { it.isNotEmpty() }
                        ?: atlasData.relationships[rel.target]?.achieves
                            ?.firstOrNull { it.target.startsWith("AML.T") }?.target
                        ?: "UNKNOWN"

                    atlasDatabase.relationshipsQueries.insertRelationship(
                        step_id = rel.stepId,
                        source_id = rel.source,
                        target_id = rel.target,
                        relationship_type = rel.relationshipType,
                        description = rel.description,
                        tactic_id = tacticId,
                        leads_to = rel.leadsTo
                    )
                }
                group.employs.forEach { rel ->
                    // relationship schema requires tactic_id
                    // Sometimes tactic is present in 'employs' relationship
                    val tacticId = rel.tactic.takeIf { it.isNotEmpty() } 
                        ?: atlasData.relationships[rel.target]?.achieves
                            ?.firstOrNull { it.target.startsWith("AML.TA") }?.target 
                        ?: "UNKNOWN"
                    
                    atlasDatabase.relationshipsQueries.insertRelationship(
                        step_id = rel.stepId,
                        source_id = rel.source,
                        target_id = rel.target,
                        relationship_type = rel.relationshipType,
                        description = rel.description,
                        tactic_id = tacticId,
                        leads_to = rel.leadsTo
                    )
                }
                group.achieves.forEach { rel ->
                    val tacticId = rel.tactic.takeIf { it.isNotEmpty() }
                        ?: atlasData.relationships[rel.target]?.achieves
                            ?.firstOrNull { it.target.startsWith("AML.TA") }?.target
                        ?: "UNKNOWN"

                    atlasDatabase.relationshipsQueries.insertRelationship(
                        step_id = rel.stepId,
                        source_id = rel.source,
                        target_id = rel.target,
                        relationship_type = rel.relationshipType,
                        description = rel.description,
                        tactic_id = tacticId,
                        leads_to = rel.leadsTo
                    )
                }
            }
        }

        // todo: add error handling
        _state.update { it.copy(isImportSuccessful = true) }
    }

    suspend fun getTacticsWithTechniques(): Pair<List<Technique>, List<Tactic>> = withContext(Dispatchers.IO) {
        val allTechniques = mutableListOf<Technique>()
        val tactics = atlasDatabase.tacticsQueries.selectAllTactics().executeAsList().map { tactic ->
            val tacticTechniques = atlasDatabase.techniqueQueries.selectTechniquesByTactic(tactic.id).executeAsList()
                .map { it.toDomainModel(tactic.id) }
            allTechniques.addAll(tacticTechniques)
            tactic.toDomainModel(
                techniques = tacticTechniques.map { it.id }
            )
        }.sortedBy { it.position }
        println("INFO: fetched from db tactics : ${tactics.size}, techniques: ${allTechniques.size}")
        return@withContext Pair(allTechniques, tactics)
    }

    suspend fun getAttackVectors(techniques: List<String>): List<AttackVector> = withContext(Dispatchers.IO){
        val relatedCaseStudies = techniques.flatMap { _techniqueId ->
            atlasDatabase.relationshipsQueries.selectRelationshipsByTargetTechnique(_techniqueId)
                .executeAsList()
                .mapNotNull {
                    if (it.relationship_type == "employs") it.source_id else null
                }
        }.distinct()

        val attackVectors = relatedCaseStudies.flatMap {
            atlasDatabase.relationshipsQueries.selectRelationshipsByCaseStudy(it)
                .executeAsList()
                .map { _relationship ->
                    _relationship.toAttackVector()
                }
        }
        println("For techniques: $techniques found attack vectors :\n\t${attackVectors.map { "${it.stepId} ${it.tactic}" }}")
        return@withContext attackVectors
    }

    suspend fun getMittigations(techniques: List<String>): List<Mitigation> = withContext(Dispatchers.IO) {
        val mitigations: List<Mitigation> = techniques.flatMap { _techId ->
                atlasDatabase.relationshipsQueries.selectRelationshipsByTargetTechnique(_techId)
                    .executeAsList()
                    .mapNotNull { _relationship ->
                        if (_relationship.relationship_type == "mitigates" && _relationship.target_id == _techId) {
                            val mitigations = atlasDatabase.mitigationQueries.selectMitigationById(_relationship.source_id)
                                .executeAsOne()
                            Mitigation(
                                id = _relationship.source_id,
                                name = mitigations.name,
                                mitigationDescription = mitigations.description,
                                relationshipDescription = _relationship.description,
                                targetTechnique = _techId,
                                categories = mitigations.categories,
                                lifecyclePhases = mitigations.lifecycle_phases,
                                isRelevant = true
                            )
                    } else null
            }
        }
        return@withContext mitigations
    }

    suspend fun getAllMitigations(): List<Mitigation> = withContext(Dispatchers.IO) {
        val relationships = atlasDatabase.relationshipsQueries.selectAllMitigationRelationships().executeAsList()
        val mitigations = relationships.mapNotNull { _relationship ->
            val mitigationData = atlasDatabase.mitigationQueries.selectMitigationById(_relationship.source_id)
                .executeAsOneOrNull() ?: return@mapNotNull null
            Mitigation(
                id = _relationship.source_id,
                name = mitigationData.name,
                mitigationDescription = mitigationData.description,
                relationshipDescription = _relationship.description,
                targetTechnique = _relationship.target_id,
                categories = mitigationData.categories,
                lifecyclePhases = mitigationData.lifecycle_phases,
                isRelevant = true
            )
        }
        return@withContext mitigations
    }

    val importState: Flow<Boolean> = _state.map { it.isImportSuccessful }
}
