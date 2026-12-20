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
