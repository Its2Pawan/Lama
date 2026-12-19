// Lama by Its2Pawan
package com.itspawan.lama

import com.itspawan.lama.core.ControlsJson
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
    }
}
