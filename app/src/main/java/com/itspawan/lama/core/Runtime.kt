// Lama by Its2Pawan - bundled runtime extraction + version manager.
// Clean-room implementation. Runtime binaries (mobile OpenJDK, GL4ES,
// LWJGL) are prepacked into the APK at build time by
// scripts/fetch-runtime.sh and credited in LICENSES.md.
package com.itspawan.lama.core

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object RuntimeManager {
    /** Which components were prepacked into this APK (assets manifest). */
    fun bundledComponents(ctx: Context): Map<String, String> = try {
        val text = ctx.assets.open("components/components.json").bufferedReader().readText()
        val o = JSONObject(text)
        listOf("jre8", "jre17", "jre21", "gl4es", "lwjgl").associateWith { o.optString(it, "missing") }
    } catch (e: Exception) { emptyMap() }

    // codeCacheDir: Android W^X - app-writable filesDir binaries get
    // error=13 Permission denied on targetSdk 29+. codeCacheDir is the
    // directory Android reserves for executable code.
    fun runtimeDir(ctx: Context, major: Int) = File(ctx.codeCacheDir, "runtimes/jre$major")
    // W^X (Android 14 log): exec from codeCacheDir is ALSO Permission
    // denied on targetSdk 29+, linker64 included. The Java launcher is
    // packed at build time as jniLibs liblama_java<major>.so, extracted
    // by Android into nativeLibraryDir - the one exec-allowed location.
    // JRE libs/classes still come from runtimeDir via JAVA_HOME/LD path.
    fun javaLauncher(ctx: Context, major: Int): File =
        File(ctx.applicationInfo.nativeLibraryDir, "liblama_java$major.so")
    fun javaExec(ctx: Context, major: Int): File {
        val native = javaLauncher(ctx, major)
        return if (native.exists()) native else File(runtimeDir(ctx, major), "bin/java")
    }
    // chmod +x recursively on bin files and every .so (zip extract
    // drops unix permissions, so bin/java is not executable otherwise).
    // NOTE: line comments only here - a slash-star inside a Kotlin block
    // comment nests and leaves the comment unclosed (broke builds 17/18).
    fun fixPermissions(dir: File) {
        if (!dir.exists()) return
        dir.walkTopDown().forEach { f ->
            if (f.isFile && (f.parentFile?.name == "bin" || f.name.endsWith(".so") ||
                    f.name.endsWith(".so.1") || !f.name.contains("."))) {
                f.setExecutable(true, false); f.setReadable(true, false)
            }
        }
        // Also ask the shell chmod, belt and braces.
        try { Runtime.getRuntime().exec(arrayOf("/system/bin/chmod","-R","755",
            File(dir,"bin").absolutePath)).waitFor() } catch (e: Exception) {}
    }
    // .extracting marker: an interrupted unpack is never mistaken for ready.
    // JRE native-lib dirs differ by major: Java 8 keeps libjli/libjvm under
    // lib/aarch64/jli and lib/aarch64/server, Java 17/21 use lib/jli and
    // lib/server. bin/java links libjli.so at exec time, so every one of
    // these must be on LD_LIBRARY_PATH or the JVM dies instantly with
    // library "libjli.so" not found (Boss screenshot, 1.12.1/Java 8).
    fun libraryDirs(ctx: Context, major: Int): List<File> {
        val root = runtimeDir(ctx, major)
        val known = listOf("lib", "lib/server", "lib/jli",
            "lib/aarch64", "lib/aarch64/server", "lib/aarch64/jli",
            "lib/arm", "lib/arm/server", "lib/arm/jli")
            .map { File(root, it) }
        // Plus wherever libjli/libjvm actually landed, layout-proof.
        val found = listOf("libjli.so", "libjvm.so").mapNotNull { findLib(root, it)?.parentFile }
        return (known + found).filter { it.isDirectory }
            .distinctBy { it.absolutePath }
    }
    fun findLib(root: File, name: String): File? =
        if (!root.isDirectory) null
        else root.walkTopDown().maxDepth(5).firstOrNull { it.isFile && it.name == name }
    // Extract completeness: bin/java alone is NOT ready - a partial unpack
    // without libjli/libjvm only fails later at exec with a cryptic error.
    fun missingParts(ctx: Context, major: Int): List<String> {
        val d = runtimeDir(ctx, major)
        val missing = mutableListOf<String>()
        if (!File(d, "bin/java").exists()) missing.add("bin/java")
        if (findLib(d, "libjli.so") == null) missing.add("libjli.so")
        if (findLib(d, "libjvm.so") == null) missing.add("libjvm.so")
        return missing
    }
    fun isExtracted(ctx: Context, major: Int): Boolean =
        !File(runtimeDir(ctx, major), ".extracting").exists() &&
            missingParts(ctx, major).isEmpty()
    /** Bundled Java majors still needing their one-time automatic unpack. */
    fun pendingMajors(ctx: Context): List<Int> =
        listOf(8, 17, 21).filter { isBundled(ctx, it) && !isExtracted(ctx, it) }
    private val extractLock = Any()
    fun isBundled(ctx: Context, major: Int): Boolean = try {
        ctx.assets.open("components/jre$major-arm64.zip").close(); true
    } catch (e: Exception) { false }

    fun status(ctx: Context, major: Int): String = when {
        isExtracted(ctx, major) -> "Ready (extracted): ${runtimeDir(ctx, major).absolutePath}"
        isBundled(ctx, major) -> "Java $major is inside this APK and unpacks automatically - no manual step."
        else -> "Java $major is not included in this APK yet, so the game cannot start. Fix: install the latest Lama build (Java 8/17/21 prepacked). Or download a runtime archive from the Download screen."
    }

    /** Automatic first-run unpack of the prepacked JRE zip (called by the
     *  app itself on first launch and on PLAY - never a manual user step).
     *  Progress 0f..1f. Call off the main thread. */
    fun extract(ctx: Context, major: Int, onProgress: (Float, String) -> Unit): String =
        synchronized(extractLock) { extractLocked(ctx, major, onProgress) }

    /** Ensure Java [major] is ready, unpacking automatically if bundled. */
    fun ensureReady(ctx: Context, major: Int, onProgress: (Float, String) -> Unit): Boolean {
        if (isExtracted(ctx, major)) { fixPermissions(runtimeDir(ctx, major)); return true }
        if (!isBundled(ctx, major)) return false
        val missing = missingParts(ctx, major)
        if (missing.isNotEmpty() && File(runtimeDir(ctx, major), "bin/java").exists())
            onProgress(0f, "Java $major unpack incomplete (missing ${missing.joinToString(", ")}) - re-extracting")
        onProgress(0f, "Preparing Java $major automatically (one time)...")
        extract(ctx, major, onProgress)
        return isExtracted(ctx, major)
    }

    private fun extractLocked(ctx: Context, major: Int, onProgress: (Float, String) -> Unit): String {
        if (isExtracted(ctx, major)) return "Java $major already ready."
        if (!isBundled(ctx, major)) return status(ctx, major)
        val dest = runtimeDir(ctx, major).apply { mkdirs() }
        File(dest, ".extracting").writeText("Lama by Its2Pawan")
        val total = try { ctx.assets.openFd("components/jre$major-arm64.zip").length } catch (e: Exception) { -1L }
        var done = 0L; var files = 0
        ZipInputStream(ctx.assets.open("components/jre$major-arm64.zip").buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val out = File(dest, entry.name)
                // Zip-slip guard
                if (!out.canonicalPath.startsWith(dest.canonicalPath)) { zip.closeEntry(); entry = zip.nextEntry; continue }
                if (entry.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024); var n: Int
                        while (zip.read(buf).also { n = it } > 0) { o.write(buf, 0, n); done += n }
                    }
                    files++
                    if (files % 40 == 0) onProgress(
                        if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f,
                        "Extracting Java $major: $files files")
                }
                zip.closeEntry(); entry = zip.nextEntry
            }
        }
        fixPermissions(dest)
        val missing = missingParts(ctx, major)
        if (missing.isEmpty()) File(dest, ".extracting").delete()
        onProgress(1f, "Java $major ready ($files files)")
        return if (missing.isEmpty()) "Java $major ready: ${dest.absolutePath}"
               else "Unpack finished but missing ${missing.joinToString(", ")} - archive layout unexpected."
    }
}

/** Mojang version manager: manifest -> version json -> client jar,
 *  libraries and asset index, with SHA-1 verification, progress and
 *  resume (HTTP Range on .part files). Like Pojav's version management,
 *  written from scratch against Mojang's public piston-meta API. */
object VersionManager {
    data class Progress(val fraction: Float, val label: String)

    fun versionDir(ctx: Context, version: String) = File(ctx.filesDir, "versions/$version")
    fun isInstalled(ctx: Context, version: String): Boolean {
        val d = versionDir(ctx, version)
        return File(d, "$version.jar").exists() && File(d, "$version.json").exists()
    }

    /** Real library check for launch progress: present / total artifact jars. */
    fun libraryStats(ctx: Context, version: String): Pair<Int, Int> = try {
        val vjson = JSONObject(File(versionDir(ctx, version), "$version.json").readText())
        val libs = vjson.optJSONArray("libraries") ?: return 0 to 0
        var present = 0; var total = 0
        val libDir = File(ctx.filesDir, "libraries")
        for (i in 0 until libs.length()) {
            val artifact = libs.getJSONObject(i)
                .optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
            total++
            if (File(libDir, artifact.getString("path")).exists()) present++
        }
        present to total
    } catch (e: Exception) { 0 to 0 }

    /** Asset index id from version json + whether it is on disk. */
    fun assetIndexStatus(ctx: Context, version: String): Pair<String, Boolean> = try {
        val vjson = JSONObject(File(versionDir(ctx, version), "$version.json").readText())
        val id = vjson.optJSONObject("assetIndex")?.optString("id") ?: ""
        id to (id.isNotEmpty() && File(ctx.filesDir, "assets/indexes/$id.json").exists())
    } catch (e: Exception) { "" to false }

    fun clientJarMb(ctx: Context, version: String): Long =
        File(versionDir(ctx, version), "$version.jar").let { if (it.exists()) it.length() / 1048576 else 0 }

    private fun sha1(f: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024); var n: Int
            while (input.read(buf).also { n = it } > 0) md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Download with resume + optional SHA-1 verify. Returns true if ok. */
    fun download(url: String, dest: File, expectedSha1: String? = null,
                 onBytes: (Long, Long) -> Unit = { _, _ -> }): Boolean {
        if (dest.exists() && (expectedSha1 == null || sha1(dest) == expectedSha1)) return true
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", "Lama-by-Its2Pawan")
        if (part.exists() && part.length() > 0) conn.setRequestProperty("Range", "bytes=${part.length()}-")
        conn.connect()
        val append = conn.responseCode == 206 && part.exists()
        if (conn.responseCode !in 200..299) return false
        val total = conn.contentLengthLong + if (append) part.length() else 0
        var done = if (append) part.length() else 0L
        conn.inputStream.use { input ->
            java.io.FileOutputStream(part, append).use { out ->
                val buf = ByteArray(64 * 1024); var n: Int
                while (input.read(buf).also { n = it } > 0) {
                    out.write(buf, 0, n); done += n; onBytes(done, total)
                }
            }
        }
        if (expectedSha1 != null && sha1(part) != expectedSha1) { part.delete(); return false }
        if (dest.exists()) dest.delete()
        return part.renameTo(dest)
    }

    /** Full install of one Minecraft version. Call off the main thread. */
    fun install(ctx: Context, version: String, onProgress: (Progress) -> Unit): String {
        val dir = versionDir(ctx, version).apply { mkdirs() }
        onProgress(Progress(0.02f, "Fetching version manifest"))
        val manifest = JSONObject(URL(
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json").readText())
        val versions = manifest.getJSONArray("versions")
        var meta: JSONObject? = null
        for (i in 0 until versions.length()) {
            val v = versions.getJSONObject(i)
            if (v.getString("id") == version) { meta = v; break }
        }
        meta ?: return "Version $version not found in Mojang manifest."
        val jsonFile = File(dir, "$version.json")
        if (!download(meta.getString("url"), jsonFile, meta.optString("sha1").ifEmpty { null }))
            return "Failed to download $version.json (SHA-1 mismatch or network)."
        val vjson = JSONObject(jsonFile.readText())

        val client = vjson.getJSONObject("downloads").getJSONObject("client")
        onProgress(Progress(0.08f, "Downloading client jar"))
        if (!download(client.getString("url"), File(dir, "$version.jar"), client.optString("sha1").ifEmpty { null })
            { d, t -> if (t > 0) onProgress(Progress(0.08f + 0.35f * d / t, "Client jar ${d / 1048576}/${t / 1048576} MB")) })
            return "Client jar download failed or SHA-1 mismatch."

        val libs = vjson.optJSONArray("libraries")
        val libDir = File(ctx.filesDir, "libraries").apply { mkdirs() }
        var ok = 0; var total = 0
        if (libs != null) for (i in 0 until libs.length()) {
            val lib = libs.getJSONObject(i)
            val artifact = lib.optJSONObject("downloads")?.optJSONObject("artifact") ?: continue
            total++
            val dest = File(libDir, artifact.getString("path"))
            if (download(artifact.getString("url"), dest, artifact.optString("sha1").ifEmpty { null })) ok++
            onProgress(Progress(0.43f + 0.45f * (i + 1) / libs.length(), "Libraries $ok/$total"))
        }

        val assetIndex = vjson.optJSONObject("assetIndex")
        if (assetIndex != null) {
            onProgress(Progress(0.92f, "Downloading asset index"))
            download(assetIndex.getString("url"),
                File(ctx.filesDir, "assets/indexes/${assetIndex.getString("id")}.json"),
                assetIndex.optString("sha1").ifEmpty { null })
        }
        onProgress(Progress(1f, "Installed $version"))
        return "Installed Minecraft $version (client + $ok/$total libraries + asset index, SHA-1 verified)."
    }
}
