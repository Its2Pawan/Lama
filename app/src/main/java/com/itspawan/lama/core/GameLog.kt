// Lama by Its2Pawan - shared live game log.
// One log bus for the launch screen AND the game screen, so JVM output
// stays visible after GameActivity opens (before this, JVM lines went to
// a callback in the background MainActivity and the game screen was black
// with no log at all). Also mirrored to files/logs/latest.log for sharing.
package com.itspawan.lama.core

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object GameLog {
    private val lines = mutableListOf<String>()
    private var logFile: File? = null
    @Volatile var exited: Boolean = false
        private set
    @Volatile var exitCode: Int = Int.MIN_VALUE
        private set

    fun file(ctx: Context): File = File(ctx.filesDir, "logs/latest.log")

    // Start a fresh launch log with a diagnostics header.
    @Synchronized
    fun begin(ctx: Context, header: List<String>) {
        lines.clear(); exited = false; exitCode = Int.MIN_VALUE
        val f = file(ctx)
        try {
            f.parentFile?.mkdirs()
            f.writeText("")
        } catch (e: Exception) { }
        logFile = f
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        add("[Lama by Its2Pawan] Launch log $stamp")
        add("Device: ${Build.MANUFACTURER} ${Build.MODEL} - Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        add("ABI: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
        header.forEach { add(it) }
    }

    @Synchronized
    fun add(line: String) {
        val clean = line.trimEnd()
        if (clean.isEmpty()) return
        // The launch overlay callback and GameLauncher both report JVM
        // lines; drop exact consecutive duplicates.
        if (lines.lastOrNull() == clean) return
        lines.add(clean)
        while (lines.size > 5000) lines.removeAt(0)
        try { logFile?.appendText(clean + "\n") } catch (e: Exception) { }
    }

    @Synchronized
    fun snapshot(): List<String> = lines.toList()

    // Full log text for save/share .txt (file on disk is complete).
    @Synchronized
    fun fullText(ctx: Context): String {
        val f = file(ctx)
        val disk = try { if (f.exists()) f.readText() else "" } catch (e: Exception) { "" }
        return if (disk.isNotBlank()) disk else lines.joinToString("\n") + "\n"
    }

    // Copy full log to a .txt file for sharing/saving.
    fun txtFile(ctx: Context): File {
        val out = File(ctx.filesDir, "logs/lama-launch-log.txt")
        out.parentFile?.mkdirs(); out.writeText(fullText(ctx)); return out
    }

    @Synchronized
    fun markExited(code: Int) {
        exited = true; exitCode = code
        add("JVM exited with code $code")
        diagnose().forEach { add(it) }
        add("Tap Share log and send this file to Its2Pawan for a fix.")
    }

    // Plain-language diagnosis from the actual JVM output. Honest: this
    // names the failing layer, it does not pretend the game rendered.
    @Synchronized
    fun diagnose(): List<String> {
        // Diagnose only real JVM output, not our own diagnostics header
        // (the header mentions GLFW, which used to false-trigger the GLFW
        // diagnosis for a plain libjli.so loader failure).
        val start = lines.indexOfLast { it.startsWith("Starting JVM") }
        val text = (if (start >= 0) lines.drop(start) else lines).joinToString("\n")
        val out = mutableListOf<String>()
        when {
            text.contains("Pointer tag", ignoreCase = true) ||
                text.contains("tag truncated", ignoreCase = true) ||
                exitCode == 134 ->
                out.add("DIAGNOSIS: native crash (SIGABRT, exit 134) - Android heap " +
                    "tagging / tagged pointers vs OpenJDK+LWJGL native code. This build " +
                    "disables heap tagging (memtagMode=off + mallopt in the native JVM " +
                    "launcher) and uses lwjglx for LWJGL2 games (MC <=1.12.2). If it still " +
                    "aborts, share this log - the abort line above names the library.")
            text.contains("Permission denied") || text.contains("error=13") ->
                out.add("DIAGNOSIS: Android W^X blocked executing Java from a writable " +
                    "directory (OpenJDK launcher re-execs JAVA_HOME/bin/java). This build " +
                    "uses liblama_jvm.so in-process libjvm loading instead; if the header " +
                    "shows nativeJvm=false, install the latest build.")
            text.contains("libjli.so") || text.contains("CANNOT LINK EXECUTABLE") ||
                Regex("""library "[^"]+[.]so" not found""").containsMatchIn(text) ->
                out.add("DIAGNOSIS: the Java binary could not load its own native library " +
                    "(libjli.so). Java 8 keeps it in lib/aarch64/jli, so LD_LIBRARY_PATH " +
                    "must include the JRE lib, lib/server, lib/jli and lib/aarch64 dirs. " +
                    "This build sets all of them and re-extracts an incomplete Java unpack; " +
                    "if it still fails, share this log.")
            text.contains("UnsatisfiedLinkError") || text.contains("no lwjgl") ||
                text.contains("Failed to load library") ->
                out.add("DIAGNOSIS: a native library failed to load (LWJGL/GLFW/GL4ES). " +
                    "Check the UnsatisfiedLinkError line above for the exact .so name.")
            text.contains("GLFW error") || text.contains("Failed to create window") ||
                text.contains("glfwCreateWindow") || text.contains("No context is current") ->
                out.add("DIAGNOSIS: GLFW could not create a window. The Android GLFW port " +
                    "needs a native window surface from the launcher process; Lama does " +
                    "not have that in-process surface bridge yet, so the game window " +
                    "cannot appear. This is the known missing piece, not a settings issue.")
            text.contains("HeadlessException") || text.contains("awt", ignoreCase = true) &&
                text.contains("Exception") ->
                out.add("DIAGNOSIS: AWT/caciocavallo bridge failed. Check cacio jars in the " +
                    "diagnostics header above (count must not be 0).")
            text.contains("ClassNotFoundException") || text.contains("NoClassDefFoundError") ->
                out.add("DIAGNOSIS: a Java class is missing from the classpath. The missing " +
                    "class name is in the stack trace above; usually a library did not download.")
            text.contains("OutOfMemoryError") ->
                out.add("DIAGNOSIS: JVM ran out of memory. Lower RAM in Manage or close other apps.")
            else ->
                out.add("DIAGNOSIS: no known pattern matched. The last error lines above " +
                    "are the real cause; share this log.")
        }
        return out
    }

    // True once the game itself reports a created window / GL context,
    // so the log panel can auto-hide. Never faked: only real JVM lines.
    @Synchronized
    fun gameWindowReady(): Boolean {
        if (exited) return false
        return lines.any {
            it.contains("OpenGL version") || it.contains("LWJGL version") ||
                it.contains("Created: ") && it.contains("atlas", ignoreCase = true) ||
                it.contains("Setting user:") || it.contains("Narrator library")
        }
    }
}
