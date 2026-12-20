// Lama by Its2Pawan - clean-room implementation
package com.itspawan.lama.core

object Brand {
    const val LAUNCHER_NAME = "Lama"
    const val AUTHOR = "Its2Pawan"
    const val VERSION = "1.3.2"
}

data class Instance(
    val id: String = System.currentTimeMillis().toString(),
    var name: String = "Survival",
    var version: String = "1.12.1",
    var java: String = "Auto",
    var renderer: String = "Auto",
    var ramMb: Int = 2048,
    var jvmArgs: String = "-XX:+UseG1GC",
    var resolutionScale: Int = 100,
    var pinned: Boolean = false,
    var playMinutes: Long = 0,
    var loader: String = "Vanilla",
    var controlProfile: String = ""
)

data class Account(
    val id: String = System.currentTimeMillis().toString(),
    var username: String = "Player",
    var type: String = "Local", // Local or Microsoft
    var uuid: String = "",
    var iconUri: String = "",   // user-picked profile icon/logo (persisted URI)
    var bannerUri: String = ""  // user-picked profile banner (persisted URI)
)

// Mod loaders selectable per instance (persisted on Instance.loader).
val LOADERS = listOf("Vanilla", "Fabric", "Forge", "Quilt", "NeoForge")

data class ControlButton(
    val id: String,
    var label: String,
    var key: String,
    var x: Float, var y: Float,
    var size: Float = 64f,
    var opacity: Float = 0.85f,
    var shape: String = "round", // round, square, joystick, hotbar
    var type: String = "button", // button, toggle, joystick, dpad, mousepad, hotbar, scroll
    var toggle: Boolean = false,
    var macro: String = "" // comma-separated keys, e.g. "SHIFT,W" - empty = single key
)

/** One full controls layout (Pojav-type, clean-room): buttons + feel settings + gamepad map. */
data class ControlProfile(
    val id: String = System.currentTimeMillis().toString(),
    var name: String = "Default",
    var buttons: MutableList<ControlButton> = ControlsJson.defaults().toMutableList(),
    var sensitivity: Float = 1f,
    var deadzone: Float = 0.15f,
    var cameraSmoothing: Float = 0.3f,
    var invertY: Boolean = false,
    var haptics: Boolean = true,
    var gamepad: MutableMap<String, String> = mutableMapOf(
        "A" to "SPACE", "B" to "SHIFT", "X" to "E", "Y" to "Q",
        "LB" to "MOUSE_LEFT", "RB" to "MOUSE_RIGHT", "LT" to "CTRL", "RT" to "F",
        "Start" to "ESC", "Select" to "TAB", "L3" to "CTRL", "R3" to "F5")
)

data class ThemePreset(
    var name: String = "Lama Violet",
    var accent: Long = 0xFF9B30FF,
    var background: Long = 0xFF000000,
    var surface: Long = 0xFF0B0B0B,
    var corner: Int = 18,
    var blur: Float = 0.4f,
    var dim: Float = 0.55f,
    var font: String = "Lama Body",
    var uiScale: Float = 1f,
    var animSpeed: Float = 1f
)

object JavaPicker {
    /** Auto-select Java by Minecraft version. Pure logic, unit-tested. */
    fun javaFor(version: String): Int {
        val parts = version.removePrefix("1.").split(".", "-", " ").mapNotNull { it.toIntOrNull() }
        val minor = parts.getOrNull(0) ?: return 21
        return when {
            minor <= 16 -> 8
            minor == 17 -> 16
            minor <= 20 -> 17
            else -> 21
        }
    }
    fun era(version: String): String {
        val minor = version.removePrefix("1.").split(".").firstOrNull()?.toIntOrNull() ?: 99
        return when { minor <= 12 -> "legacy"; minor <= 16 -> "modern"; else -> "current" }
    }
}

object ControlsJson {
    private fun esc(v: String) = v.replace("\\", "\\\\").replace("\"", "\\\"")
    fun export(buttons: List<ControlButton>): String =
        buttons.joinToString(",", "[", "]") {
            """{"id":"${esc(it.id)}","label":"${esc(it.label)}","key":"${esc(it.key)}","x":${it.x},"y":${it.y},"size":${it.size},"opacity":${it.opacity},"shape":"${esc(it.shape)}","type":"${esc(it.type)}","toggle":${it.toggle},"macro":"${esc(it.macro)}"}"""
        }
    fun exportProfile(p: ControlProfile): String {
        val gp = p.gamepad.entries.joinToString(",") { "\"${esc(it.key)}\":\"${esc(it.value)}\"" }
        return """{"name":"${esc(p.name)}","sensitivity":${p.sensitivity},"deadzone":${p.deadzone},"cameraSmoothing":${p.cameraSmoothing},"invertY":${p.invertY},"haptics":${p.haptics},"gamepad":{$gp},"buttons":${export(p.buttons)}}"""
    }
    fun importProfile(json: String): ControlProfile? {
        importPojav(json)?.let { return it }
        val btnStart = json.indexOf("\"buttons\"")
        val buttons = if (btnStart >= 0) import(json.substring(btnStart)) else import(json)
        if (buttons.isEmpty()) return null
        fun str(k: String) = Regex("\"" + k + "\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1) ?: ""
        fun num(k: String, d: Float) = Regex("\"" + k + "\"\\s*:\\s*([0-9.]+)").find(json)?.groupValues?.get(1)?.toFloatOrNull() ?: d
        fun bool(k: String, d: Boolean) = Regex("\"" + k + "\"\\s*:\\s*(true|false)").find(json)?.groupValues?.get(1)?.toBoolean() ?: d
        val p = ControlProfile(name = str("name").ifEmpty { "Imported" }, buttons = buttons.toMutableList(),
            sensitivity = num("sensitivity", 1f), deadzone = num("deadzone", 0.15f),
            cameraSmoothing = num("cameraSmoothing", 0.3f), invertY = bool("invertY", false), haptics = bool("haptics", true))
        val gpStart = json.indexOf("\"gamepad\"")
        if (gpStart >= 0) {
            val gpEnd = json.indexOf("}", gpStart)
            if (gpEnd > gpStart) Regex("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"")
                .findAll(json.substring(gpStart, gpEnd)).forEach { m ->
                    if (m.groupValues[1] != "gamepad") p.gamepad[m.groupValues[1]] = m.groupValues[2] }
        }
        return p
    }

    // Pojav/Amethyst control JSON compatibility (own parser, format reference only):
    // {"version":8,"mControlDataList":[{name,keycodes:[GLFW ints],dynamicX,dynamicY,width,height,isToggle}],"mJoystickDataList":[...]}
    private val GLFW_KEYS = mapOf(32 to "SPACE",39 to "'",44 to ",",45 to "-",46 to ".",47 to "/",
        48 to "0",49 to "1",50 to "2",51 to "3",52 to "4",53 to "5",54 to "6",55 to "7",56 to "8",57 to "9",
        59 to ";",61 to "=",65 to "A",66 to "B",67 to "C",68 to "D",69 to "E",70 to "F",71 to "G",72 to "H",
        73 to "I",74 to "J",75 to "K",76 to "L",77 to "M",78 to "N",79 to "O",80 to "P",81 to "Q",82 to "R",
        83 to "S",84 to "T",85 to "U",86 to "V",87 to "W",88 to "X",89 to "Y",90 to "Z",256 to "ESC",
        257 to "ENTER",258 to "TAB",259 to "BACKSPACE",262 to "RIGHT",263 to "LEFT",264 to "DOWN",265 to "UP",
        290 to "F1",291 to "F2",292 to "F3",293 to "F4",294 to "F5",295 to "F6",296 to "F7",297 to "F8",
        340 to "SHIFT",341 to "CTRL",342 to "ALT",344 to "SHIFT",345 to "CTRL",346 to "ALT",
        -1 to "MOUSE_LEFT", -2 to "MOUSE_RIGHT")
    private fun evalPos(expr: String, fallback: Float): Float {
        if (expr.isBlank()) return fallback
        var e = expr.replace("\${screen_width}", "1000").replace("\${screen_height}", "500")
            .replace("\${width}", "64").replace("\${height}", "64").replace("\${margin}", "8")
            .replace("\${left}", "0").replace("\${top}", "0").replace("\${right}", "1000").replace("\${bottom}", "500")
            .replace("%", "/100*1000")
        e = e.replace(Regex("[^0-9+\\-*/.() ]"), "")
        if (e.isBlank()) return fallback
        // tiny safe evaluator: split top-level + and - (no nested parens support beyond stripping)
        e = e.replace("(", "").replace(")", "")
        var total = 0f; var sign = 1f
        for (part in e.split(Regex("(?=[+-])"))) {
            val t = part.trim(); if (t.isEmpty()) continue
            val sgn = if (t.startsWith("-")) -1f else 1f
            val body = t.trimStart('+', '-')
            var v = 1f; var first = true
            for (f in body.split("*")) {
                val bits = f.split("/")
                var fv = bits[0].trim().toFloatOrNull() ?: 0f
                for (d in bits.drop(1)) { val dv = d.trim().toFloatOrNull() ?: 1f; if (dv != 0f) fv /= dv }
                v = if (first) fv else v * fv; first = false
            }
            total += sgn * v
        }
        return total.coerceIn(0f, 960f)
    }
    fun importPojav(json: String): ControlProfile? {
        if (!json.contains("mControlDataList") && !json.contains("mJoystickDataList")) return null
        val out = mutableListOf<ControlButton>()
        fun objectsAfter(key: String): List<String> {
            val start = json.indexOf(key); if (start < 0) return emptyList()
            val arr = json.indexOf("[", start); if (arr < 0) return emptyList()
            var depth = 0; var objStart = -1; val res = mutableListOf<String>()
            for (i in arr until json.length) {
                when (json[i]) {
                    '{' -> { if (depth == 0) objStart = i; depth++ }
                    '}' -> { depth--; if (depth == 0 && objStart >= 0) { res += json.substring(objStart, i + 1); objStart = -1 } }
                    ']' -> if (depth == 0) return res
                }
            }
            return res
        }
        fun str(o: String, k: String) = Regex("\"" + k + "\"\\s*:\\s*\"([^\"]*)\"").find(o)?.groupValues?.get(1) ?: ""
        fun num(o: String, k: String, d: Float) = Regex("\"" + k + "\"\\s*:\\s*(-?[0-9.]+)").find(o)?.groupValues?.get(1)?.toFloatOrNull() ?: d
        for (o in objectsAfter("mControlDataList")) {
            val name = str(o, "name").ifEmpty { "Btn" }
            val codes = Regex("\"keycodes\"\\s*:\\s*\\[([^\\]]*)\\]").find(o)?.groupValues?.get(1)
                ?.split(",")?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
            val keys = codes.mapNotNull { GLFW_KEYS[it] }
            val w = num(o, "width", 64f); val h = num(o, "height", w)
            val x = if (o.contains("dynamicX")) evalPos(str(o, "dynamicX"), num(o, "x", 40f)) else num(o, "x", 40f)
            val y = if (o.contains("dynamicY")) evalPos(str(o, "dynamicY"), num(o, "y", 40f)) else num(o, "y", 40f)
            val toggle = o.contains("\"isToggle\":true") || o.contains("\"isToggle\": true")
            out += ControlButton("pojav" + out.size, name, keys.firstOrNull() ?: name.uppercase(),
                x, y.coerceIn(0f, 460f), maxOf(w, h).coerceIn(36f, 180f), 0.85f,
                if (w == h) "round" else "square", if (toggle) "toggle" else "button",
                toggle, if (keys.size > 1) keys.joinToString(",") else "")
        }
        for (o in objectsAfter("mJoystickDataList")) {
            val w = num(o, "width", 140f)
            val x = if (o.contains("dynamicX")) evalPos(str(o, "dynamicX"), 40f) else num(o, "x", 40f)
            val y = if (o.contains("dynamicY")) evalPos(str(o, "dynamicY"), 250f) else num(o, "y", 250f)
            out += ControlButton("pojavjoy" + out.size, str(o, "name").ifEmpty { "Move" }, "WASD",
                x, y.coerceIn(0f, 400f), w.coerceIn(80f, 200f), 0.65f, "joystick", "joystick")
        }
        if (out.isEmpty()) return null
        return ControlProfile(name = "Imported (Pojav)", buttons = out)
    }
    fun import(json: String): List<ControlButton> {
        val out = mutableListOf<ControlButton>()
        Regex("""\{[^}]+\}""").findAll(json).forEach { m ->
            val s = m.value
            fun str(k: String) = Regex(""""$k"\\s*:\\s*"([^"]*)"""").find(s)?.groupValues?.get(1) ?: ""
            fun num(k: String, d: Float) = Regex(""""$k"\\s*:\\s*([0-9.]+)""").find(s)?.groupValues?.get(1)?.toFloatOrNull() ?: d
            if (str("label").isNotEmpty()) {
                val shape = str("shape").ifEmpty { "round" }
                val type = str("type").ifEmpty { when (shape) {
                    "joystick" -> "joystick"; "mousepad" -> "mousepad"; "hotbar" -> "hotbar"; else -> "button" } }
                out += ControlButton(str("id").ifEmpty { out.size.toString() }, str("label"), str("key"),
                    num("x", 40f), num("y", 40f), num("size", 64f), num("opacity", 0.85f), shape,
                    type, s.contains("\"toggle\":true") || s.contains("\"toggle\": true"), str("macro"))
            }
        }
        return out
    }
    // Pojav-style default layout (clean-room): joystick left, actions right,
    // hotbar bottom-centre, mouse-pad area centre-right for camera/look.
    fun defaults(): List<ControlButton> = listOf(
        ControlButton("joy", "Move", "WASD", 40f, 250f, 150f, 0.65f, "joystick", "joystick"),
        ControlButton("w", "W", "W", 105f, 170f, 56f, 0.7f),
        ControlButton("a", "A", "A", 40f, 240f, 56f, 0.7f),
        ControlButton("s", "S", "S", 105f, 310f, 56f, 0.7f),
        ControlButton("d", "D", "D", 170f, 240f, 56f, 0.7f),
        ControlButton("pad", "Look", "MOUSE", 430f, 90f, 260f, 0.25f, "mousepad", "mousepad"),
        ControlButton("jump", "Jump", "SPACE", 760f, 300f, 84f),
        ControlButton("sneak", "Sneak", "SHIFT", 660f, 340f, 68f, type = "toggle", toggle = true),
        ControlButton("sprint", "Sprint", "CTRL", 660f, 250f, 68f, type = "toggle", toggle = true),
        ControlButton("attack", "Hit", "MOUSE_LEFT", 760f, 190f, 72f),
        ControlButton("use", "Use", "MOUSE_RIGHT", 850f, 260f, 72f),
        ControlButton("inv", "Bag", "E", 850f, 50f, 60f, 0.85f, "square"),
        ControlButton("chat", "Chat", "T", 770f, 50f, 60f, 0.85f, "square"),
        ControlButton("pause", "II", "ESC", 40f, 40f, 52f, 0.85f, "square"),
        ControlButton("hotbar", "Hotbar", "1-9", 300f, 420f, 320f, 0.9f, "hotbar", "hotbar"),
        ControlButton("drop", "Drop", "Q", 560f, 340f, 56f),
        ControlButton("swap", "Swap", "F", 850f, 130f, 56f, 0.85f, "square"),
        ControlButton("f3", "F3", "F3", 690f, 50f, 52f, 0.85f, "square"),
        ControlButton("dpad", "D-Pad", "ARROWS", 40f, 90f, 120f, 0.6f, "square", "dpad"),
        ControlButton("scroll", "Scroll", "WHEEL", 900f, 180f, 56f, 0.8f, "square", "scroll")
    )
    val KEYS = listOf("W","A","S","D","SPACE","SHIFT","CTRL","ALT","E","Q","F","R","T","TAB","ESC",
        "1","2","3","4","5","6","7","8","9","F3","F5","MOUSE_LEFT","MOUSE_RIGHT","MOUSE","WASD","ARROWS","WHEEL")
}
