// Lama by Its2Pawan - Modrinth mod + modpack downloads.
// Clean-room implementation against Modrinth's public API (api.modrinth.com).
package com.itspawan.lama.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.ZipInputStream

data class ModHit(
    val slug: String,
    val title: String,
    val description: String,
    val downloads: Long,
    val projectType: String
)

object Modrinth {
    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", "Lama-by-Its2Pawan (Minecraft launcher)")
        if (conn.responseCode !in 200..299) throw RuntimeException("Modrinth HTTP ${conn.responseCode}")
        return conn.inputStream.bufferedReader().readText()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Search mods or modpacks. loader/gameVersion may be null for "any". */
    fun search(query: String, projectType: String, loader: String?, gameVersion: String?): List<ModHit> {
        val facets = mutableListOf(listOf("project_type:$projectType"))
        if (!loader.isNullOrBlank() && loader != "Any") facets += listOf("categories:${loader.lowercase()}")
        if (!gameVersion.isNullOrBlank()) facets += listOf("versions:$gameVersion")
        val facetJson = JSONArray(facets.map { JSONArray(it) }).toString()
        val url = "https://api.modrinth.com/v2/search?query=" + enc(query) +
            "&limit=30&index=downloads&facets=" + enc(facetJson)
        val hits = JSONObject(get(url)).getJSONArray("hits")
        return (0 until hits.length()).map {
            val o = hits.getJSONObject(it)
            ModHit(o.getString("slug"), o.getString("title"),
                o.optString("description"), o.optLong("downloads"),
                o.optString("project_type", projectType))
        }
    }

    /** Newest compatible version file for a project. Returns (url, filename, sha1). */
    fun latestFile(slug: String, loader: String?, gameVersion: String?): Triple<String, String, String?>? {
        val params = mutableListOf<String>()
        if (!loader.isNullOrBlank() && loader != "Any")
            params += "loaders=" + enc(JSONArray(listOf(loader.lowercase())).toString())
        if (!gameVersion.isNullOrBlank())
            params += "game_versions=" + enc(JSONArray(listOf(gameVersion)).toString())
        val url = "https://api.modrinth.com/v2/project/" + enc(slug) + "/version" +
            if (params.isEmpty()) "" else "?" + params.joinToString("&")
        val versions = JSONArray(get(url))
        if (versions.length() == 0) return null
        val files = versions.getJSONObject(0).getJSONArray("files")
        var chosen: JSONObject? = null
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            if (f.optBoolean("primary")) { chosen = f; break }
            if (chosen == null) chosen = f
        }
        chosen ?: return null
        return Triple(chosen.getString("url"), chosen.getString("filename"),
            chosen.optJSONObject("hashes")?.optString("sha1")?.ifEmpty { null })
    }

    /** Download a mod jar into the instance mods folder. */
    fun downloadMod(slug: String, loader: String?, gameVersion: String?, modsDir: File,
                    onBytes: (Long, Long) -> Unit = { _, _ -> }): String {
        val file = latestFile(slug, loader, gameVersion)
            ?: return "No compatible version of $slug for ${loader ?: "any loader"} / ${gameVersion ?: "any Minecraft version"}."
        modsDir.mkdirs()
        val dest = File(modsDir, file.second)
        val ok = VersionManager.download(file.first, dest, file.third, onBytes)
        return if (ok) "Installed ${file.second} (${formatBytes(dest.length())}) into mods folder."
               else "Download of ${file.second} failed or SHA-1 mismatch. Tap Download again to resume."
    }

    /** Download a .mrpack then import it into the instance directory. */
    fun downloadModpack(slug: String, gameVersion: String?, packDir: File, instanceDir: File,
                        onProgress: (Float, String) -> Unit = { _, _ -> }): String {
        val file = latestFile(slug, null, gameVersion)
            ?: return "No compatible modpack version of $slug for ${gameVersion ?: "any Minecraft version"}."
        packDir.mkdirs()
        val dest = File(packDir, file.second)
        onProgress(0.02f, "Downloading ${file.second}")
        val ok = VersionManager.download(file.first, dest, file.third) { d, t ->
            if (t > 0) onProgress(0.02f + 0.38f * d / t, "${file.second} ${formatBytes(d)} / ${formatBytes(t)}")
        }
        if (!ok) return "Modpack download failed or SHA-1 mismatch. Tap Download again to resume."
        return importMrpack(dest, instanceDir, onProgress)
    }

    /**
     * Import a .mrpack (Modrinth modpack format): read modrinth.index.json,
     * download every required client file (SHA-1 verified) into the instance
     * directory, then extract overrides/ on top. Zip-slip guarded.
     */
    fun importMrpack(pack: File, instanceDir: File,
                     onProgress: (Float, String) -> Unit = { _, _ -> }): String {
        instanceDir.mkdirs()
        var indexJson: String? = null
        ZipInputStream(pack.inputStream().buffered()).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                if (e.name == "modrinth.index.json") indexJson = zip.readBytes().decodeToString()
                zip.closeEntry(); e = zip.nextEntry
            }
        }
        val index = indexJson?.let { JSONObject(it) }
            ?: return "Not a valid .mrpack: modrinth.index.json missing."
        val packName = index.optString("name", pack.name)
        val mcVersion = index.optJSONObject("dependencies")?.optString("minecraft", "") ?: ""
        val files = index.optJSONArray("files") ?: JSONArray()
        var ok = 0; var skipped = 0; var total = 0
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            val env = f.optJSONObject("env")?.optString("client", "required") ?: "required"
            if (env == "unsupported") { skipped++; continue }
            val path = f.getString("path")
            val dest = File(instanceDir, path)
            if (!dest.canonicalPath.startsWith(instanceDir.canonicalPath)) { skipped++; continue }
            val urls = f.optJSONArray("downloads") ?: JSONArray()
            if (urls.length() == 0) { skipped++; continue }
            total++
            val sha1 = f.optJSONObject("hashes")?.optString("sha1")?.ifEmpty { null }
            var done = false
            for (u in 0 until urls.length()) {
                if (VersionManager.download(urls.getString(u), dest, sha1)) { done = true; break }
            }
            if (done) ok++
            onProgress(0.4f + 0.5f * (i + 1) / maxOf(1, files.length()),
                "Modpack files $ok/$total")
        }
        // overrides/ (and client-overrides/) extracted last, on top.
        var overrideCount = 0
        ZipInputStream(pack.inputStream().buffered()).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                val name = e.name
                val rel = when {
                    name.startsWith("overrides/") -> name.removePrefix("overrides/")
                    name.startsWith("client-overrides/") -> name.removePrefix("client-overrides/")
                    else -> null
                }
                if (rel != null && rel.isNotEmpty() && !e.isDirectory) {
                    val out = File(instanceDir, rel)
                    if (out.canonicalPath.startsWith(instanceDir.canonicalPath)) {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it) }
                        overrideCount++
                    }
                }
                zip.closeEntry(); e = zip.nextEntry
            }
        }
        onProgress(1f, "Modpack imported")
        return "Imported modpack \"$packName\"" +
            (if (mcVersion.isNotEmpty()) " for Minecraft $mcVersion" else "") +
            ": $ok/$total files downloaded (SHA-1 verified), $overrideCount override files, $skipped skipped."
    }
}
