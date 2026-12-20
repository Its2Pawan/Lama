// Lama by Its2Pawan
package com.itspawan.lama

import com.itspawan.lama.core.ControlsJson
import com.itspawan.lama.core.ControlProfile
import com.itspawan.lama.core.JavaPicker
import org.junit.Assert.assertEquals
import org.junit.Test

class CoreTests {
    @Test fun javaSelection() {
        assertEquals(8, JavaPicker.javaFor("1.8.9"))
        assertEquals(8, JavaPicker.javaFor("1.12.2"))
        assertEquals(17, JavaPicker.javaFor("1.20.1"))
        assertEquals(21, JavaPicker.javaFor("1.21.4"))
    }
    @Test fun controlsRoundTrip() {
        val buttons = ControlsJson.defaults()
        val back = ControlsJson.import(ControlsJson.export(buttons))
        assertEquals(buttons.size, back.size)
        assertEquals("Jump", back.first { it.id == "jump" }.label)
        assertEquals("joystick", back.first { it.id == "joy" }.type)
        assertEquals(true, back.first { it.id == "sneak" }.toggle)
    }
    @Test fun defaultExtraButtons() {
        val byId = ControlsJson.defaults().associateBy { it.id }
        // Pojav-like default + extra useful buttons must all be present.
        assertEquals("F5", byId.getValue("f5").key)
        assertEquals("F3", byId.getValue("f3").key)
        assertEquals("F2", byId.getValue("f2").key)
        assertEquals("TAB", byId.getValue("tab").key)
        assertEquals("Q", byId.getValue("drop").key)
        assertEquals("F", byId.getValue("swap").key)
        assertEquals("CTRL", byId.getValue("sprint").key)
        assertEquals(true, byId.getValue("sprint").toggle)
        // Migration set = exactly the extra buttons, all in defaults.
        assertEquals(ControlsJson.EXTRA_DEFAULT_IDS,
            ControlsJson.extraDefaults().map { it.id }.toSet())
        // No duplicate ids and everything inside the 1000x500 canvas.
        assertEquals(byId.size, ControlsJson.defaults().size)
        ControlsJson.defaults().forEach {
            assert(it.x >= 0f && it.x < 1000f && it.y >= 0f && it.y < 500f)
        }
    }
    @Test fun profileRoundTrip() {
        val p = ControlProfile(name = "PvP", sensitivity = 1.8f, deadzone = 0.2f)
        p.gamepad["A"] = "E"
        val back = ControlsJson.importProfile(ControlsJson.exportProfile(p))!!
        assertEquals("PvP", back.name)
        assertEquals(1.8f, back.sensitivity, 0.01f)
        assertEquals("E", back.gamepad["A"])
        assertEquals(p.buttons.size, back.buttons.size)
    }
}
