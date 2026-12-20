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
        if (File(dest, "lwjgl-3.3.3-natives/arm64-v8a/liblwjgl.so").exists() &&
            File(dest, "lwjgl3/3.3.3/lwjgl-lwjglx.jar").exists()) return true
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
        // Every line goes to the shared GameLog (visible on the game
        // screen + saved to logs/latest.log) and to the launch overlay.
        fun emit(line: String) { GameLog.add(line); log(line) }
        // Incomplete Java unpack (bin/java but no libjli/libjvm) re-extracts
        // here instead of dying at exec with library "libjli.so" not found.
        if (!RuntimeManager.isExtracted(ctx, major))
            RuntimeManager.ensureReady(ctx, major) { _, label -> emit(label) }
        val jreRoot = RuntimeManager.runtimeDir(ctx, major)
        val jreLibDirs = RuntimeManager.libraryDirs(ctx, major)
        val nativesPath = File(nativesDir(ctx), "lwjgl-3.3.3-natives/arm64-v8a")
        val cacioDir = if (major <= 8) "caciocavallo" else "caciocavallo17"
        val cacioJars = File(nativesDir(ctx), cacioDir).listFiles()
            ?.filter { it.name.endsWith(".jar") }?.sortedBy { it.name } ?: emptyList()
        val lwjgl3Jars = File(nativesDir(ctx), "lwjgl3/3.3.3").listFiles()
            ?.filter { it.name.endsWith(".jar") && !it.name.contains("vulkan") }
            ?.sortedBy { it.name } ?: emptyList()
        GameLog.begin(ctx, listOf(
            "Instance: ${inst.name} - Minecraft ${inst.version} - loader ${inst.loader} - Java $major - RAM ${inst.ramMb} MB - renderer ${inst.renderer}",
            "Java exec: ${nativeJvm(ctx).absolutePath} " +
                "exists=${nativeJvm(ctx).exists()} nativeJvm=${nativeJvm(ctx).exists()} " +
                "(in-process libjvm launcher; OpenJDK bin/java re-exec is W^X blocked)",
            "LWJGL natives: ${nativesPath.absolutePath} exists=${nativesPath.exists()} " +
                "libs=${nativesPath.list()?.sorted()?.joinToString(",") ?: "none"}",
            "Renderer lib: libng_gl4es.so exists=${rendererReady(ctx)} in ${ctx.applicationInfo.nativeLibraryDir}",
            "PojavExec lib: libpojavexec.so exists=" +
                "${File(ctx.applicationInfo.nativeLibraryDir, "libpojavexec.so").exists()} " +
                "(lwjglx GLFW System.loadLibrary, java.library.path includes nativeLibraryDir)",
            "Caciocavallo jars: ${cacioJars.size} ${cacioJars.map { it.name }}",
            "JRE libs: libjli=${RuntimeManager.findLib(jreRoot, "libjli.so")?.absolutePath} " +
                "libjvm=${RuntimeManager.findLib(jreRoot, "libjvm.so")?.absolutePath} " +
                "missing=${RuntimeManager.missingParts(ctx, major)}",
            "LD_LIBRARY_PATH dirs: ${jreLibDirs.joinToString(":") { it.absolutePath }}",
            "Surface bridge: NOT linked yet - JVM runs as a separate process, " +
                "so GLFW has no Android window surface. If the game window does " +
                "not appear, that bridge is the missing piece (see DIAGNOSIS on exit)."
        ))
        val vDir = VersionManager.versionDir(ctx, inst.version)
        val vjson = JSONObject(File(vDir, "${inst.version}.json").readText())
        val mainClass = vjson.optString("mainClass", "net.minecraft.client.main.Main")
        val libDir = File(ctx.filesDir, "libraries")
        val cp = mutableListOf<String>()
        val libs = vjson.optJSONArray("libraries")
        var missingLibs = 0
        var isLwjgl2 = false
        if (libs != null) for (i in 0 until libs.length()) {
            val lib = libs.getJSONObject(i)
            // Respect Mojang OS rules (treated as Linux/aarch64, like the
            // mobile OpenJDK reports) instead of loading every OS variant.
            val rules = lib.optJSONArray("rules")
            if (rules != null) {
                var allowed = false
                for (r in 0 until rules.length()) {
                    val rule = rules.getJSONObject(r)
                    val osName = rule.optJSONObject("os")?.optString("name") ?: ""
                    val match = osName.isEmpty() || osName == "linux"
                    if (match) allowed = rule.optString("action") == "allow"
                }
                if (!allowed) continue
            }
            val a = lib.optJSONObject("downloads")
                ?.optJSONObject("artifact") ?: continue
            val libName = lib.optString("name")
            if (libName.startsWith("org.lwjgl:lwjgl:2") ||
                libName.startsWith("org.lwjgl.lwjgl:lwjgl:2")) isLwjgl2 = true
            // MC <=1.12.2 ships LWJGL2 (desktop natives, no Android build).
            // Exclude its jars; lwjglx (LWJGL2 API on LWJGL3) replaces them.
            if (libName.contains("lwjgl") && !libName.contains(":3") ||
                libName.contains("jinput") || libName.contains("jutils")) continue
            val f = File(libDir, a.getString("path"))
            if (f.exists()) cp.add(f.absolutePath) else missingLibs++
        }
        if (missingLibs > 0) emit("WARNING: $missingLibs libraries missing on disk - game may crash with ClassNotFound")
        if (isLwjgl2) {
            // lwjglx first so org.lwjgl.* (LWJGL2 API) resolves to the
            // compatibility layer, then LWJGL3 core jars + natives path.
            val lwjglx = lwjgl3Jars.filter { it.name.contains("lwjglx") }
            val rest = lwjgl3Jars.filter { !it.name.contains("lwjglx") }
            (lwjglx + rest).forEach { cp.add(it.absolutePath) }
            emit("LWJGL2 game detected: using lwjglx compatibility layer on LWJGL3 " +
                "(${lwjgl3Jars.size} jars, lwjglx=${lwjglx.isNotEmpty()})")
            if (lwjglx.isEmpty()) emit("WARNING: lwjgl-lwjglx.jar missing - install latest Lama APK (prepack)")
        }
        // caciocavallo AWT bridge jars (only the set matching this Java)
        cacioJars.forEach { cp.add(it.absolutePath) }
        if (cacioJars.isEmpty()) emit("WARNING: no caciocavallo jars found - AWT bridge missing")
        cp.add(File(vDir, "${inst.version}.jar").absolutePath)

        val gameDir = File(ctx.filesDir, "instances/${inst.id}").apply { mkdirs() }
        val assetId = vjson.optJSONObject("assetIndex")?.optString("id") ?: ""
        val javaBin = if (nativeJvm(ctx).exists()) nativeJvm(ctx).absolutePath else RuntimeManager.javaExec(ctx, major).absolutePath
        val natives = File(nativesDir(ctx), "lwjgl-3.3.3-natives/arm64-v8a").absolutePath
        val cmd = mutableListOf(javaBin,
            "-Xmx${inst.ramMb}M", "-Xms512M",
            "-Djava.library.path=$natives:${ctx.applicationInfo.nativeLibraryDir}:" +
                jreLibDirs.joinToString(":") { it.absolutePath },
            "-Dorg.lwjgl.librarypath=$natives",
            "-Dorg.lwjgl.system.allocator=system",
            "-Djava.awt.headless=false",
            "-Dawt.toolkit=net.java.openjdk.cacio.ctc.CTCToolkit",
            "-Djava.awt.graphicsenv=net.java.openjdk.cacio.ctc.CTCGraphicsEnvironment",
            "-Dcacio.managed.screensize=${1280}x${720}",
            "-Dorg.lwjgl.util.NoChecks=true",
            "-Dorg.lwjgl.opengl.Display.allowSoftwareOpenGL=true",
            "-Duser.home=${gameDir.absolutePath}",
            "-Djava.home=${jreRoot.absolutePath}", "-Dos.name=Linux", "-Dos.arch=aarch64")
        val glLib = File(ctx.applicationInfo.nativeLibraryDir, "libng_gl4es.so")
        if (glLib.exists()) cmd.add("-Dorg.lwjgl.opengl.libname=${glLib.absolutePath}")
        val glfwLib = File(natives, "libglfw.so")
        if (glfwLib.exists()) cmd.add("-Dorg.lwjgl.glfw.libname=${glfwLib.absolutePath}")
        else emit("WARNING: libglfw.so not in LWJGL natives - GLFW window will fail")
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
        emit("Starting JVM: $javaBin -Xmx${inst.ramMb}M $mainClass (${cp.size} classpath entries)")
        val pb = ProcessBuilder(cmd).directory(gameDir).redirectErrorStream(true)
        // One env map for BOTH the direct exec and the linker64 fallback:
        // bin/java needs libjli.so (lib/aarch64/jli on Java 8, lib/jli on
        // 17/21) plus libjvm (server dir) on LD_LIBRARY_PATH at exec time.
        val inheritedLd = pb.environment()["LD_LIBRARY_PATH"]?.takeIf { it.isNotBlank() }
        val ldPath = (jreLibDirs.map { it.absolutePath } +
            listOf(ctx.applicationInfo.nativeLibraryDir, natives) +
            listOfNotNull(inheritedLd)).distinct().joinToString(":")
        emit("LD_LIBRARY_PATH=$ldPath")
        pb.environment().apply {
            put("HOME", gameDir.absolutePath)
            // No JAVA_HOME re-exec path: native launcher loads libjvm directly.
            put("LAMA_LIBJVM", RuntimeManager.findLib(jreRoot, "libjvm.so")?.absolutePath ?: "")
            put("LAMA_JRE_LIBDIRS", (jreLibDirs.map { it.absolutePath } +
                listOf(ctx.applicationInfo.nativeLibraryDir, natives)).distinct().joinToString(":"))
            val exp = ctx.getSharedPreferences("itspawan", Context.MODE_PRIVATE)
            put("LAMA_EXP_SURFACE", exp.getBoolean("exp_surface", false).toString())
            put("LAMA_EXP_ZINK", exp.getBoolean("exp_zink", false).toString())
            put("LD_LIBRARY_PATH", ldPath)
            put("PATH", File(jreRoot, "bin").absolutePath + ":" + (get("PATH") ?: "/system/bin"))
            // GL4ES renderer (desktop OpenGL -> OpenGL ES translation)
            put("LIBGL_ES", "3"); put("LIBGL_GL", "21")
            put("LIBGL_NOERROR", "1"); put("LIBGL_MIPMAP", "3")
            put("MESA_GLSL_VERSION_OVERRIDE", "330")
            put("POJAV_RENDERER", "opengles3")
            put("LAMA_RENDERER", inst.renderer)
        }
        RuntimeManager.fixPermissions(RuntimeManager.runtimeDir(ctx, major))
        val p = try { pb.start() } catch (e: Exception) {
            // Last-resort fallback only (old APK without native launcher):
            // linker64. On Android 14 this also gets Permission denied for
            // writable-dir binaries - the real fix is liblama_java*.so.
            emit("Direct java exec blocked (${e.message}) - retrying via /system/bin/linker64")
            val linker = if (File("/system/bin/linker64").exists()) "/system/bin/linker64" else "/system/bin/linker"
            val cmd2 = mutableListOf(linker) + cmd
            ProcessBuilder(cmd2).directory(gameDir).redirectErrorStream(true)
                .apply {
                    // linker64 resolves DT_NEEDED from LD_LIBRARY_PATH too -
                    // same full env, never a bare linker invocation.
                    environment().clear(); environment().putAll(pb.environment())
                    environment()["LD_LIBRARY_PATH"] = ldPath
                }.start()
        }
        process = p
        Thread {
            try { p.inputStream.bufferedReader().forEachLine { emit(it) } }
            catch (e: Exception) { emit("JVM output ended: ${e.message}") }
            val code = try { p.waitFor() } catch (e: Exception) { -1 }
            GameLog.markExited(code)
            log("JVM exited with code $code - see game screen log / Share log")
        }.start()
        return p
    }


    fun nativeJvm(ctx: Context) =
        File(ctx.applicationInfo.nativeLibraryDir, "liblama_jvm.so")

    // Execute a user-picked .jar (installer/mod tool) with bundled Java
    // through the same in-process native JVM launcher. Main-Class is read
    // from the jar manifest; output goes to the shared log.
    fun executeJar(ctx: Context, jar: File, major: Int, log: (String) -> Unit): Process? {
        fun emit(line: String) { GameLog.add(line); log(line) }
        if (!RuntimeManager.isExtracted(ctx, major))
            RuntimeManager.ensureReady(ctx, major) { _, label -> emit(label) }
        val mainClass = try {
            java.util.jar.JarFile(jar).use { it.manifest?.mainAttributes?.getValue("Main-Class") }
        } catch (e: Exception) { null }
        if (mainClass.isNullOrBlank()) { emit("Execute jar: no Main-Class in ${jar.name} manifest"); return null }
        val jreRoot = RuntimeManager.runtimeDir(ctx, major)
        val jreLibDirs = RuntimeManager.libraryDirs(ctx, major)
        val natives = File(nativesDir(ctx), "lwjgl-3.3.3-natives/arm64-v8a").absolutePath
        val exe = if (nativeJvm(ctx).exists()) nativeJvm(ctx) else RuntimeManager.javaExec(ctx, major)
        val cmd = listOf(exe.absolutePath, "-Xmx1024M",
            "-Djava.home=${jreRoot.absolutePath}",
            "-Djava.library.path=$natives:${ctx.applicationInfo.nativeLibraryDir}",
            "-cp", jar.absolutePath, mainClass)
        emit("Execute jar: ${jar.name} main=$mainClass java=$major exe=${exe.name}")
        val pb = ProcessBuilder(cmd).directory(jar.parentFile).redirectErrorStream(true)
        pb.environment().apply {
            put("HOME", jar.parentFile?.absolutePath ?: ctx.filesDir.absolutePath)
            put("LAMA_LIBJVM", RuntimeManager.findLib(jreRoot, "libjvm.so")?.absolutePath ?: "")
            put("LAMA_JRE_LIBDIRS", (jreLibDirs.map { it.absolutePath } +
                listOf(ctx.applicationInfo.nativeLibraryDir, natives)).distinct().joinToString(":"))
            put("LD_LIBRARY_PATH", (jreLibDirs.map { it.absolutePath } +
                listOf(ctx.applicationInfo.nativeLibraryDir, natives)).distinct().joinToString(":"))
        }
        val proc = pb.start(); process = proc
        Thread {
            try { proc.inputStream.bufferedReader().forEachLine { emit(it) } } catch (e: Exception) {}
            val code = try { proc.waitFor() } catch (e: Exception) { -1 }
            emit("Execute jar finished with code $code")
        }.start()
        return proc
    }

    fun isAlive(): Boolean = try { process?.isAlive == true } catch (e: Exception) { false }

    fun stop() { try { process?.destroy() } catch (e: Exception) { }; process = null }
}
