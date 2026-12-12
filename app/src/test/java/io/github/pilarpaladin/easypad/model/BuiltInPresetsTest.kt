package io.github.pilarpaladin.easypad.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInPresetsTest {
    @Test
    fun allThreePresetsAreReadOnlyAndDistinct() {
        assertEquals(3, BuiltInPresets.ALL.size)
        assertTrue(BuiltInPresets.ALL.all { it.isBuiltIn })
        assertEquals(listOf("preset_xbox", "preset_playstation", "preset_nintendo"), BuiltInPresets.ALL.map { it.id })
    }
}
