package com.pobedie.attackgraph.core

import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.cert.X509Certificate
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

private fun extractFstekXml(input: java.io.InputStream, stage: File) {
    ZipInputStream(input.buffered()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null && (entry.isDirectory || !entry.name.endsWith(".xml", true))) {
            entry = zip.nextEntry
        }
        require(entry != null) { "FSTEK archive contains no XML file" }
        stage.outputStream().buffered().use { zip.copyTo(it) }
    }
}

internal suspend fun parseLocalFstek(file: File): List<com.pobedie.attackgraph.core.entity.FstekAiVulnerability> {
    if (file.extension.equals("xml", true)) return parseAiVulnerabilitiesFromXml(file.path)
    require(file.extension.equals("zip", true))
    val xml = File.createTempFile("fstek-", ".xml")
    try {
        extractFstekXml(file.inputStream(), xml)
        return parseAiVulnerabilitiesFromXml(xml.path)
    } finally {
        xml.delete()
    }
}

private const val atlasBase = "https://raw.githubusercontent.com/mitre-atlas/atlas-data/main/dist/v6/"
private const val fstekUrl = "https://bdu.fstec.ru/files/documents/vulxml.zip"

internal class ImportFileCache(private val repository: MainRepository) {
    private val queries get() = repository.settingsDatabase.file_cacheQueries

    private fun directory(source: String) = File("import-cache", source).absoluteFile

    fun cached(source: String): File? {
        queries.ensureTable()
        val name = queries.lookup(source).executeAsOneOrNull()?.filename
        val dir = directory(source)
        Files.createDirectories(dir.toPath())
        dir.listFiles()?.filter { it.isFile && it.name != name }?.forEach { it.delete() }
        return dir.listFiles()?.firstOrNull { it.name == name && it.isFile }
    }

    fun latestAtlasRelease(): String {
        val name = request(atlasBase + "ATLAS-latest.yaml") { connection ->
            connection.inputStream.bufferedReader().use { it.readText().trim() }
        }
        require(Regex("""ATLAS-[0-9][A-Za-z0-9._-]*\.yaml""").matches(name)) { "Invalid ATLAS release filename" }
        return name
    }

    suspend fun downloadAtlas(name: String, current: File?): File {
        val stage = File.createTempFile("download-", ".part", directory("atlas"))
        try {
            request(atlasBase + name) { connection ->
                connection.inputStream.use { input -> stage.outputStream().use { input.copyTo(it) } }
            }
            repository.decodeAtlas(stage.readText())
            val target = File(stage.parentFile, name)
            Files.move(stage.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            queries.save("atlas", name, null)
            current?.delete()
            return target
        } finally {
            stage.delete()
        }
    }

    fun fstekLastUpdated(file: File): LocalDate? {
        val modified = queries.lookup("fstek").executeAsOneOrNull()
            ?.takeIf { it.filename == file.name }
            ?.last_modified ?: return null
        return try {
            ZonedDateTime.parse(modified, DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun fstekChanged(): Boolean = request(fstekUrl, "HEAD") {
        modified(it) != queries.lookup("fstek").executeAsOne().last_modified
    }

    suspend fun downloadFstek(current: File?): Pair<File, List<com.pobedie.attackgraph.core.entity.FstekAiVulnerability>> {
        val stage = File.createTempFile("vulxml-", ".xml", directory("fstek"))
        try {
            val date = request(fstekUrl) { connection ->
                val modified = modified(connection)
                extractFstekXml(connection.inputStream, stage)
                modified
            }
            val vulnerabilities = parseAiVulnerabilitiesFromXml(stage.path)
            queries.save("fstek", stage.name, date)
            current?.delete()
            return stage to vulnerabilities
        } catch (error: Exception) {
            stage.delete()
            throw error
        }
    }

    private fun modified(connection: HttpsURLConnection): String =
        requireNotNull(connection.getHeaderField("Last-Modified")?.takeIf { connection.lastModified > 0 }) {
            "FSTEK did not return a valid Last-Modified date"
        }

    private fun <T> request(address: String, method: String = "GET", read: (HttpsURLConnection) -> T): T {
        var uri = URI(address)
        repeat(6) {
            require(uri.scheme == "https")
            val connection = uri.toURL().openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15_000
                connection.readTimeout = 60_000
                connection.requestMethod = method
                if (uri.host == "bdu.fstec.ru" && address == fstekUrl) {
                    connection.sslSocketFactory = fstekSocketFactory
                    connection.setHostnameVerifier { host, _ -> host == "bdu.fstec.ru" }
                }
                when (val status = connection.responseCode) {
                    200 -> return read(connection)
                    301, 302, 303, 307, 308 -> uri = uri.resolve(requireNotNull(connection.getHeaderField("Location")))
                    else -> error("HTTP $status from ${uri.host}")
                }
            } finally {
                connection.disconnect()
            }
        }
        error("Too many HTTP redirects")
    }

    private val fstekSocketFactory by lazy {
        val trust = object : X509TrustManager {
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
        }
        SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }.socketFactory
    }
}
