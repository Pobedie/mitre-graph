package com.pobedie.attackgraph.core

import com.pobedie.attackgraph.settings.UserSettingsDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.security.MessageDigest

internal class KeywordCache(database: UserSettingsDb) {
    private val queries = database.keyword_cacheQueries.also { it.ensureKeywordCacheTable() }

    suspend fun getOrGenerate(
        kind: RecordKind,
        id: String,
        content: String,
        model: String,
        generate: suspend () -> List<String>,
    ): List<String> {
        val hash = MessageDigest.getInstance("SHA-256").digest(content.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        val modelName = model.trim()
        val cached = withContext(Dispatchers.IO) {
            queries.getKeywords(kind.name, id, hash, modelName).executeAsOneOrNull()
        }
        if (cached != null) return Json.decodeFromString(cached)

        val keywords = generate()
        withContext(Dispatchers.IO) {
            queries.saveKeywords(kind.name, id, hash, modelName, Json.encodeToString(keywords))
        }
        println("Generated keywords for $kind, id = $id:  $keywords")
        return keywords
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        queries.clearKeywords()
    }

    enum class RecordKind {
        Vulnerability,
        Technique,
    }
}
