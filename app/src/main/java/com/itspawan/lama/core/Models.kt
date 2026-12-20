// Lama by Its2Pawan - clean-room implementation
package com.itspawan.lama.core

object Brand {
    const val LAUNCHER_NAME = "Lama"
    const val AUTHOR = "Its2Pawan"
    const val VERSION = "1.1.0"
}

data class Instance(
    val id: String = System.currentTimeMillis().toString(),
    var name: String = "Survival",
    var version: String = "1.21.4",
    var java: String = "Auto",
    var renderer: String = "Auto",
    var ramMb: Int = 2048,
    var jvmArgs: String = "-XX:+UseG1GC",
    var resolutionScale: Int = 100,
    var pinned: Boolean = false,
    var playMinutes: Long = 0,
    var loader: String = "Vanilla"
)

data class Account(
    val id: String = System.currentTimeMillis().toString(),
    var username: String = "Player",
    var type: String = "Local" // Local or Microsoft
)

data class ControlButton(
    val id: String,
    var label: String,
    var key: String,
    var x: Float, var y: Float,
    var size: Float = 64f,
    var opacity: Float = 0.85f,
    var shape: String = "round" // round, square, joystick, hotbar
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
    fun export(buttons: List<ControlButton>): String =
        buttons.joinToString(",", "[", "]") {
            """{"id":"${it.id}","label":"${it.label}","key":"${it.key}","x":${it.x},"y":${it.y},"size":${it.size},"opacity":${it.opacity},"shape":"${it.shape}"}"""
        }
    fun import(json: String): List<ControlButton> {
        val out = mutableListOf<ControlButton>()
        Regex("""\{[^}]+\}""").findAll(json).forEach { m ->
            val s = m.value
            fun str(k: String) = Regex(""""$k"\s*:\s*"([^"]*)"""").find(s)?.groupValues?.get(1) ?: ""
            fun num(k: String, d: Float) = Regex(""""$k"\s*:\s*([0-9.]+)""").find(s)?.groupValues?.get(1)?.toFloatOrNull() ?: d
            if (str("label").isNotEmpty())
                out += ControlButton(str("id").ifEmpty { out.size.toString() }, str("label"), str("key"),
                    num("x", 40f), num("y", 40f), num("size", 64f), num("opacity", 0.85f), str("shape").ifEmpty { "round" })
        }
        return out
    }
    // Pojav-style default layout (clean-room): joystick left, actions right,
    // hotbar bottom-centre, mouse-pad area centre-right for camera/look.
    fun defaults(): List<ControlButton> = listOf(
        ControlButton("joy", "Move", "WASD", 40f, 250f, 150f, 0.65f, "joystick"),
        ControlButton("w", "W", "W", 105f, 170f, 56f, 0.7f),
        ControlButton("a", "A", "A", 40f, 240f, 56f, 0.7f),
        ControlButton("s", "S", "S", 105f, 310f, 56f, 0.7f),
        ControlButton("d", "D", "D", 170f, 240f, 56f, 0.7f),
        ControlButton("pad", "Look", "MOUSE", 430f, 90f, 260f, 0.25f, "mousepad"),
        ControlButton("jump", "Jump", "SPACE", 760f, 300f, 84f),
        ControlButton("sneak", "Sneak", "SHIFT", 660f, 340f, 68f),
        ControlButton("sprint", "Sprint", "CTRL", 660f, 250f, 68f),
        ControlButton("attack", "Hit", "MOUSE_LEFT", 760f, 190f, 72f),
        ControlButton("use", "Use", "MOUSE_RIGHT", 850f, 260f, 72f),
        ControlButton("inv", "Bag", "E", 850f, 50f, 60f, 0.85f, "square"),
        ControlButton("chat", "Chat", "T", 770f, 50f, 60f, 0.85f, "square"),
        ControlButton("pause", "II", "ESC", 40f, 40f, 52f, 0.85f, "square"),
        ControlButton("hotbar", "Hotbar", "1-9", 300f, 420f, 320f, 0.9f, "hotbar"),
        ControlButton("drop", "Drop", "Q", 560f, 340f, 56f),
        ControlButton("swap", "Swap", "F", 850f, 130f, 56f, 0.85f, "square"),
        ControlButton("f3", "F3", "F3", 690f, 50f, 52f, 0.85f, "square")
    )
}
