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
    fun defaults(): List<ControlButton> = listOf(
        ControlButton("joy", "Move", "WASD", 60f, 240f, 120f, 0.7f, "joystick"),
        ControlButton("jump", "Jump", "SPACE", 620f, 300f, 72f),
        ControlButton("sneak", "Sneak", "SHIFT", 540f, 330f, 64f),
        ControlButton("inv", "Bag", "E", 660f, 60f, 56f, 0.85f, "square"),
        ControlButton("chat", "Chat", "T", 580f, 60f, 56f, 0.85f, "square"),
        ControlButton("hotbar", "Hotbar", "1-9", 260f, 350f, 220f, 0.9f, "hotbar"),
        ControlButton("drop", "Drop", "Q", 470f, 330f, 56f),
        ControlButton("f3", "F3", "F3", 500f, 60f, 52f, 0.85f, "square")
    )
}
