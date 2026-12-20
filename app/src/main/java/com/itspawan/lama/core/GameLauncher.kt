// Lama by Its2Pawan - real JVM launch pipeline.
// Starts the bundled Java process with Minecraft classpath, LWJGL natives
// and GL4ES renderer environment, streaming output to the launch log.
// Native component binaries: AngelAuraMC Amethyst (LGPL-3.0), GL4ES (MIT),
// LWJGL (BSD-3), Mesa/OpenAL (LGPL) - see LICENSES.md. No launcher code copied.
package com.itspawan.lama.core

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

object GameLauncher {
    @Volatile var process: Process? = null

    fun nativesDir(ctx: Context) = File(ctx.filesDir, "natives")

    /** Extract bundled LWJGL natives + caciocavallo jars (one time). */
    fun ensureNatives(ctx: Context, log: (String) -> Unit): Boolean {
        val dest = nativesDir(ctx)
        if (File(dest, "lwjgl-3.3.3-natives/arm64-v8a/liblwjgl.so").exists()) return true
        return try {
            dest.mkdirs()
            ZipInputStream(ctx.assets.open("components/lwjgl-natives.zip").buffered()).use { zip ->
                var e = zip.nextEntry
                while (e != null) {
                    val out = File(dest, e.name)
                    if (out.canonicalPath.startsWith(dest.canonicalPath) && !e.isDirectory) {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { o -> zip.copyTo(o) }
                        out.setExecutable(true, false); out.setReadable(true, false)
                    }
                    zip.closeEntry(); e = zip.nextEntry
                }
            }
            log("LWJGL natives extracted: ${dest.absolutePath}")
            File(dest, "lwjgl-3.3.3-natives/arm64-v8a/liblwjgl.so").exists()
        } catch (ex: Exception) { log("Natives extract failed: ${ex.message}"); false }
    }

    fun rendererReady(ctx: Context): Boolean =
        File(ctx.applicationInfo.nativeLibraryDir, "libng_gl4es.so").exists()

    /** Build classpath + args from version json and start the JVM process. */
    fun launch(ctx: Context, inst: Instance, major: Int, username: String,
               log: (String) -> Unit): Process? {
        val vDir = VersionManager.versionDir(ctx, inst.version)
        val vjson = JSONObject(File(vDir, "${inst.version}.json").readText())
        val mainClass = vjson.optString("mainClass", "net.minecraft.client.main.Main")
        val libDir = File(ctx.filesDir, "libraries")
        val cp = mutableListOf<String>()
        val libs = vjson.optJSONArray("libraries")
        if (libs != null) for (i in 0 until libs.length()) {
            val a = libs.getJSONObject(i).optJSONObject("downloads")
                ?.optJSONObject("artifact") ?: continue
            val f = File(libDir, a.getString("path"))
            if (f.exists()) cp.add(f.absolutePath)
        }
        // caciocavallo AWT bridge jars (headless window toolkit for Android)
        nativesDir(ctx).walkTopDown().filter { it.name.endsWith(".jar") }
            .forEach { cp.add(it.absolutePath) }
        cp.add(File(vDir, "${inst.version}.jar").absolutePath)

        val gameDir = File(ctx.filesDir, "instances/${inst.id}").apply { mkdirs() }
        val assetId = vjson.optJSONObject("assetIndex")?.optString("id") ?: ""
        val javaBin = File(RuntimeManager.runtimeDir(ctx, major), "bin/java").absolutePath
        val natives = File(nativesDir(ctx), "lwjgl-3.3.3-natives/arm64-v8a").absolutePath
        val cmd = mutableListOf(javaBin,
            "-Xmx${inst.ramMb}M", "-Xms512M",
            "-Djava.library.path=$natives:${ctx.applicationInfo.nativeLibraryDir}",
            "-Dorg.lwjgl.librarypath=$natives",
            "-Dorg.lwjgl.system.allocator=system",
            "-Djava.awt.headless=false",
            "-Dawt.toolkit=net.java.openjdk.cacio.ctc.CTCToolkit",
            "-Dcacio.managed.screensize=${1280}x${720}",
            "-Duser.home=${gameDir.absolutePath}")
        if (inst.jvmArgs.isNotBlank()) cmd.addAll(inst.jvmArgs.split(" ").filter { it.isNotBlank() })
        cmd.addAll(listOf("-cp", cp.joinToString(":"), mainClass,
            "--username", username.ifBlank { "Its2Pawan" },
            "--version", inst.version,
            "--gameDir", gameDir.absolutePath,
            "--assetsDir", File(ctx.filesDir, "assets").absolutePath,
            "--assetIndex", assetId,
            "--uuid", "00000000-0000-0000-0000-000000000000",
            "--accessToken", "0", "--userType", "legacy",
            "--width", "1280", "--height", "720"))
        log("Starting JVM: $javaBin -Xmx${inst.ramMb}M $mainClass (${cp.size} classpath entries)")
        val pb = ProcessBuilder(cmd).directory(gameDir).redirectErrorStream(true)
        pb.environment().apply {
            put("HOME", gameDir.absolutePath)
            put("JAVA_HOME", RuntimeManager.runtimeDir(ctx, major).absolutePath)
            put("LD_LIBRARY_PATH",
                "${ctx.applicationInfo.nativeLibraryDir}:$natives:" +
                File(RuntimeManager.runtimeDir(ctx, major), "lib").absolutePath)
            // GL4ES renderer (desktop OpenGL -> OpenGL ES translation)
            put("LIBGL_ES", "3"); put("LIBGL_GL", "21")
            put("LIBGL_NOERROR", "1"); put("LIBGL_MIPMAP", "3")
            put("MESA_GLSL_VERSION_OVERRIDE", "330")
            put("POJAV_RENDERER", "opengles3")
            put("LAMA_RENDERER", inst.renderer)
        }
        RuntimeManager.fixPermissions(RuntimeManager.runtimeDir(ctx, major))
        val p = try { pb.start() } catch (e: Exception) {
            // W^X fallback: run the PIE java binary through the system
            // linker, which is allowed to load it (error=13 workaround).
            log("Direct java exec blocked (${e.message}) - retrying via /system/bin/linker64")
            val linker = if (File("/system/bin/linker64").exists()) "/system/bin/linker64" else "/system/bin/linker"
            val cmd2 = mutableListOf(linker) + cmd
            ProcessBuilder(cmd2).directory(gameDir).redirectErrorStream(true)
                .apply { environment().putAll(pb.environment()) }.start()
        }
        process = p
        Thread {
            try { p.inputStream.bufferedReader().forEachLine { log(it) } }
            catch (e: Exception) { log("JVM output ended: ${e.message}") }
            log("JVM exited with code ${try { p.waitFor() } catch (e: Exception) { -1 }}")
        }.start()
        return p
    }

    fun stop() { try { process?.destroy() } catch (e: Exception) { }; process = null }
}
