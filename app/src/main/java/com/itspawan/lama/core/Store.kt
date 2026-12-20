// Lama by Its2Pawan
package com.itspawan.lama.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class VersionFetch(val versions: List<Pair<String, String>>, val error: String? = null,
    val fromCache: Boolean = false, val offlineFallback: Boolean = false)

val OFFLINE_VERSIONS: List<Pair<String, String>> = listOf(
    "1.12.1" to "release", "1.21.4" to "release", "1.21.1" to "release", "1.20.6" to "release",
    "1.20.1" to "release", "1.19.4" to "release", "1.18.2" to "release",
    "1.17.1" to "release", "1.16.5" to "release", "1.15.2" to "release",
    "1.14.4" to "release", "1.13.2" to "release", "1.12.2" to "release",
    "1.11.2" to "release", "1.10.2" to "release", "1.9.4" to "release",
    "1.8.9" to "release", "1.7.10" to "release",
    "24w46a" to "snapshot", "23w51b" to "snapshot", "22w13a" to "snapshot",
    "b1.7.3" to "old_beta", "b1.8.1" to "old_beta",
    "a1.2.6" to "old_alpha", "rd-132211" to "old_alpha")

/** Local persistence (SharedPreferences JSON) + Mojang manifest + runtime checks. */
class Store(val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("itspawan", Context.MODE_PRIVATE)
    val filesDir: File = ctx.filesDir

    fun saveInstances(list: List<Instance>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().apply {
            put("id", it.id); put("name", it.name); put("version", it.version); put("java", it.java)
            put("renderer", it.renderer); put("ram", it.ramMb); put("args", it.jvmArgs)
            put("scale", it.resolutionScale); put("pinned", it.pinned); put("play", it.playMinutes); put("loader", it.loader); put("controls", it.controlProfile)
        }) }
        prefs.edit().putString("instances", arr.toString()).apply()
    }
    fun loadInstances(): MutableList<Instance> {
        val raw = prefs.getString("instances", null) ?: return mutableListOf(Instance())
        val arr = JSONArray(raw); val out = mutableListOf<Instance>()
        for (i in 0 until arr.length()) { val o = arr.getJSONObject(i)
            out += Instance(o.optString("id"), o.optString("name"), o.optString("version"), o.optString("java", "Auto"),
                o.optString("renderer", "Auto"), o.optInt("ram", 2048), o.optString("args"), o.optInt("scale", 100),
                o.optBoolean("pinned"), o.optLong("play"), o.optString("loader", "Vanilla"), o.optString("controls")) }
        return out.ifEmpty { mutableListOf(Instance()) }
    }
    fun saveAccounts(list: List<Account>) {
        val arr = JSONArray(); list.forEach { arr.put(JSONObject().apply {
            put("id", it.id); put("u", it.username); put("t", it.type)
            put("uuid", it.uuid); put("icon", it.iconUri); put("banner", it.bannerUri) }) }
        prefs.edit().putString("accounts", arr.toString()).apply()
    }
    fun loadAccounts(): MutableList<Account> {
        val raw = prefs.getString("accounts", null) ?: return mutableListOf(Account(username = "Its2Pawan"))
        val arr = JSONArray(raw); val out = mutableListOf<Account>()
        for (i in 0 until arr.length()) { val o = arr.getJSONObject(i)
            out += Account(o.optString("id"), o.optString("u"), o.optString("t", "Local"),
                o.optString("uuid"), o.optString("icon"), o.optString("banner")) }
        return out.ifEmpty { mutableListOf(Account(username = "Its2Pawan")) }
    }
    fun saveControls(list: List<ControlButton>) = prefs.edit().putString("controls", ControlsJson.export(list)).apply()
    fun loadControls(): MutableList<ControlButton> =
        prefs.getString("controls", null)?.let { ControlsJson.import(it).toMutableList() }?.ifEmpty { null }
            ?: ControlsJson.defaults().toMutableList()

    /** Control profiles: list of profile JSON + active profile id. Migrates old single layout. */
    fun saveProfiles(list: List<ControlProfile>, activeId: String) {
        val arr = JSONArray(); list.forEach { arr.put(JSONObject(ControlsJson.exportProfile(it)).put("pid", it.id)) }
        prefs.edit().putString("control_profiles", arr.toString()).putString("control_active", activeId).apply()
    }
    fun loadProfiles(): MutableList<ControlProfile> {
        val raw = prefs.getString("control_profiles", null)
        var out: MutableList<ControlProfile>? = null
        if (raw != null) {
            val arr = JSONArray(raw); val parsed = mutableListOf<ControlProfile>()
            for (i in 0 until arr.length()) { val o = arr.getJSONObject(i)
                ControlsJson.importProfile(o.toString())?.let { prof ->
                    parsed += prof.copy(id = o.optString("pid").ifEmpty { prof.id }) } }
            if (parsed.isNotEmpty()) out = parsed
        }
        val profiles = out ?: mutableListOf(ControlProfile(name = "Default", buttons = loadControls()))
        migrateDefaultExtras(profiles)
        return profiles
    }

    // One-time migration: existing saved "Default" profile gets the new
    // extra buttons (F5/F3/F2/Tab/Drop/Swap/Sprint) appended if missing.
    // User positions and other profiles are untouched; the flag stops the
    // buttons coming back if the user deletes them later.
    private fun migrateDefaultExtras(profiles: MutableList<ControlProfile>) {
        if (prefs.getBoolean("controls_extra_v2", false)) return
        prefs.edit().putBoolean("controls_extra_v2", true).apply()
        val def = profiles.firstOrNull { it.name == "Default" } ?: return
        val have = def.buttons.map { it.id }.toSet()
        val missing = ControlsJson.extraDefaults().filter { it.id !in have }
        if (missing.isEmpty()) return
        def.buttons.addAll(missing)
        saveProfiles(profiles, activeProfileId ?: def.id)
    }
    var activeProfileId: String? get() = prefs.getString("control_active", null)
        set(v) = prefs.edit().putString("control_active", v).apply()

    fun saveTheme(t: ThemePreset) = prefs.edit().putString("theme", themeToJson(t)).apply()
    fun loadTheme(): ThemePreset {
        val saved = prefs.getString("theme", null)?.let { themeFromJson(it) } ?: return ThemePreset()
        // One-time fix: older builds defaulted to blue (Midnight Sky).
        // Reset that old default to Lama Violet once; a later user choice
        // of blue in Theme Studio is kept (flag is already set by then).
        if (!prefs.getBoolean("theme_violet_default_v2", false)) {
            prefs.edit().putBoolean("theme_violet_default_v2", true).apply()
            if (saved.accent == 0xFF2E9BE6 && saved.name in listOf("Midnight Sky", "Default")) {
                val fixed = saved.copy(name = "Lama Violet", accent = 0xFF9B30FF)
                saveTheme(fixed); return fixed
            }
        }
        return saved
    }
    fun themeToJson(t: ThemePreset) = JSONObject().apply {
        put("name", t.name); put("accent", t.accent); put("bg", t.background); put("surface", t.surface)
        put("corner", t.corner); put("blur", t.blur.toDouble()); put("dim", t.dim.toDouble())
        put("font", t.font); put("scale", t.uiScale.toDouble()); put("anim", t.animSpeed.toDouble())
    }.toString()
    fun themeFromJson(s: String): ThemePreset { val o = JSONObject(s); return ThemePreset(
        o.optString("name", "Lama Violet"), o.optLong("accent", 0xFF9B30FF), o.optLong("bg", 0xFF000000),
        o.optLong("surface", 0xFF0B0B0B), o.optInt("corner", 18), o.optDouble("blur", 0.4).toFloat(),
        o.optDouble("dim", 0.55).toFloat(), o.optString("font", "Lama Body"),
        o.optDouble("scale", 1.0).toFloat(), o.optDouble("anim", 1.0).toFloat()) }

    /** Replay mic-mix toggle (needs RECORD_AUDIO, asked in Manage screen). */
    // Azure app (public client) id for Microsoft device-code sign-in.
    // Entered by the user; no client secret is ever stored.
    var msClientId: String get() = prefs.getString("ms_client_id", "") ?: ""
        set(v) = prefs.edit().putString("ms_client_id", v.trim()).apply()
    // Version search is OFF by default; user enables it with the toggle.
    var versionSearchEnabled: Boolean get() = prefs.getBoolean("version_search", false)
        set(v) = prefs.edit().putBoolean("version_search", v).apply()
    var expSurface: Boolean get() = prefs.getBoolean("exp_surface", false); set(v) = prefs.edit().putBoolean("exp_surface", v).apply()
    var expZink: Boolean get() = prefs.getBoolean("exp_zink", false); set(v) = prefs.edit().putBoolean("exp_zink", v).apply()
    var expFpsOverlay: Boolean get() = prefs.getBoolean("exp_fps", false); set(v) = prefs.edit().putBoolean("exp_fps", v).apply()
    var micMix: Boolean get() = prefs.getBoolean("mic_mix", false); set(v) = prefs.edit().putBoolean("mic_mix", v).apply()
    var onboarded: Boolean get() = prefs.getBoolean("onboarded", false); set(v) = prefs.edit().putBoolean("onboarded", v).apply()
    var bgImage: String? get() = prefs.getString("bg", null); set(v) = prefs.edit().putString("bg", v).apply()
    var log: String get() = prefs.getString("log", "") ?: ""; set(v) = prefs.edit().putString("log", v.takeLast(20000)).apply()

    /** Fetch Mojang version manifest with disk cache + offline fallback. */
    fun fetchVersions(): VersionFetch {
        val cache = File(filesDir, "version_manifest.json")
        return try {
            val conn = URL("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            val text = conn.inputStream.bufferedReader().readText()
            val parsed = parseVersions(text)
            if (parsed.isEmpty()) throw IllegalStateException("Manifest had no versions")
            cache.writeText(text)
            VersionFetch(parsed)
        } catch (e: Exception) {
            val cached = runCatching { if (cache.exists()) parseVersions(cache.readText()) else emptyList() }
                .getOrDefault(emptyList())
            if (cached.isNotEmpty()) VersionFetch(cached, error = e.message ?: "Network error", fromCache = true)
            else VersionFetch(OFFLINE_VERSIONS, error = e.message ?: "Network error", offlineFallback = true)
        }
    }
    private fun parseVersions(text: String): List<Pair<String, String>> {
        val arr = JSONObject(text).getJSONArray("versions"); val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); out += o.getString("id") to o.getString("type") }
        return out
    }

    /** Runtime health: a Java runtime folder with bin/java present. */
    fun runtimeStatus(javaMajor: Int): String = RuntimeManager.status(ctx, javaMajor)
    fun launchCheck(inst: Instance): String {
        val major = if (inst.java == "Auto") JavaPicker.javaFor(inst.version) else inst.java.toIntOrNull() ?: 21
        val status = runtimeStatus(major)
        return if (RuntimeManager.isExtracted(ctx, major)) "Launching ${inst.name} (${inst.version}) with Java $major, ${inst.renderer} renderer, ${inst.ramMb} MB RAM."
        else status
    }
}

/** Recursive size of a file/dir in bytes (call off the main thread). */
fun dirSizeBytes(f: File): Long =
    if (!f.exists()) 0L else if (f.isFile) f.length()
    else f.listFiles()?.sumOf { dirSizeBytes(it) } ?: 0L

fun formatBytes(b: Long): String = when {
    b >= 1_000_000_000 -> "%.2f GB".format(b / 1e9)
    b >= 1_000_000 -> "%.1f MB".format(b / 1e6)
    b >= 1_000 -> "%.0f KB".format(b / 1e3)
    else -> "$b B"
}
