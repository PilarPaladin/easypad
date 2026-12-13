package io.github.pilarpaladin.easypad.storage

import io.github.pilarpaladin.easypad.input.TouchRouter
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GlyphStyle
import io.github.pilarpaladin.easypad.model.LayoutTheme
import io.github.pilarpaladin.easypad.model.StickSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LayoutRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun jsonRoundTripOpacityClampingAndReadOnlyEnforcementWork() {
        val storeFile = File(tempFolder.root, "layouts_v1.json")
        val repo = LayoutRepository(storeFile)
        try {
            // Built-in presets cannot be overwritten or deleted
            assertFalse(repo.upsertUserLayout(BuiltInPresets.XBOX))
            assertFalse(repo.deleteUserLayout(BuiltInPresets.XBOX.id))

            // Duplicate built-in, customize theme/glyphs/opacity (clamping 0.0 -> 0.25 floor)
            val copy = repo.duplicateLayout(BuiltInPresets.PLAYSTATION)
            val customized = copy.copy(
                name = "My PS Custom",
                glyphStyle = GlyphStyle.NINTENDO,
                theme = LayoutTheme.AMBER_NOIR,
                opacity = 0.0f
            )
            assertTrue(repo.upsertUserLayout(customized))
            repo.flushForTests()

            // Reload from disk in fresh repository instance
            val reloaded = LayoutRepository(storeFile)
            try {
                assertFalse(reloaded.corruptFileDetected)
                assertEquals(1, reloaded.userLayouts.value.size)
                val loaded = reloaded.userLayouts.value.first()
                assertEquals("My PS Custom", loaded.name)
                assertEquals(GlyphStyle.NINTENDO, loaded.glyphStyle)
                assertEquals(LayoutTheme.AMBER_NOIR, loaded.theme)
                assertEquals(GamepadLayout.MIN_OPACITY, loaded.opacity, 0.001f)
                assertFalse(loaded.isBuiltIn)
            } finally {
                reloaded.close()
            }
        } finally {
            repo.close()
        }
    }

    @Test
    fun corruptStoredJsonIsHandledNonDestructively() {
        val storeFile = File(tempFolder.root, "layouts_v1.json")
        val corruptText = "{ not valid json !!!"
        storeFile.writeText(corruptText)

        val repo = LayoutRepository(storeFile)
        try {
            assertTrue(repo.corruptFileDetected)
            assertTrue(repo.corruptFileNotice.value != null)
            assertTrue(repo.userLayouts.value.isEmpty())
            // Corrupt file must NOT be overwritten on load
            assertEquals(corruptText, storeFile.readText())
            assertFalse(repo.corruptBackupFile.exists())

            // Saving a new layout must back up the corrupt file to layouts_v1.corrupt.bak first
            repo.createBlankLayout("Fresh Layout")
            repo.flushForTests()
            assertTrue("Expected corrupt backup file at ${repo.corruptBackupFile}", repo.corruptBackupFile.exists())
            assertEquals("layouts_v1.corrupt.bak", repo.corruptBackupFile.name)
            assertEquals(corruptText, repo.corruptBackupFile.readText())
            assertFalse(repo.corruptFileDetected)
            assertTrue(repo.corruptFileNotice.value?.contains("layouts_v1.corrupt.bak") == true)

            // Notice can be dismissed cleanly
            repo.dismissCorruptNotice()
            assertNull(repo.corruptFileNotice.value)
        } finally {
            repo.close()
        }
    }

    @Test
    fun exportImportAndLenientHexColorParsingWork() {
        assertEquals(0xFF107C10.toInt(), LayoutTheme.parseHexColorOrNull("#107C10"))
        assertEquals(0xFF107C10.toInt(), LayoutTheme.parseHexColorOrNull("107c10"))
        assertEquals(0x80107C10.toInt(), LayoutTheme.parseHexColorOrNull("#80107C10"))
        assertNull(LayoutTheme.parseHexColorOrNull("invalid"))

        val storeFile = File(tempFolder.root, "layouts_v1.json")
        val repo = LayoutRepository(storeFile)
        try {
            val exported = repo.exportLayoutJson(BuiltInPresets.XBOX)
            val imported = repo.importLayoutJson(exported).getOrThrow()
            assertFalse(imported.isBuiltIn)
            assertEquals(BuiltInPresets.XBOX.controls.size, imported.controls.size)
            assertEquals(1, repo.userLayouts.value.size)
        } finally {
            repo.close()
        }
    }

    @Test
    fun legacyStickJsonWithoutAreaOrDeadzoneFieldsLoadsCleanly() {
        val legacyJson = """
            {
              "schemaVersion": 1,
              "layouts": [
                {
                  "id": "user_legacy",
                  "name": "Legacy Pad",
                  "isBuiltIn": false,
                  "controls": [
                    {
                      "type": "io.github.pilarpaladin.easypad.model.ControlElement.Stick",
                      "id": "ls_old",
                      "cx": 0.25,
                      "cy": 0.5,
                      "width": 0.40,
                      "height": 0.45,
                      "side": "LEFT",
                      "mode": "DYNAMIC",
                      "throwRadius": 0.13
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val decoded = LayoutJsonCodec.decodeStore(legacyJson).getOrThrow()
        assertEquals(1, decoded.size)
        val stick = decoded.first().controls.first() as io.github.pilarpaladin.easypad.model.ControlElement.Stick
        assertEquals(0.40f, stick.activeWidth(), 0.001f)
        assertEquals(0.45f, stick.activeHeight(), 0.001f)
        assertEquals(io.github.pilarpaladin.easypad.model.StickAnchorMode.STATIONARY, stick.anchorMode)
        assertEquals(0.12f, stick.effectiveDeadzone(), 0.001f)
    }

    @Test
    fun duplicateAutoNumberingAndDirectRenameWorkCleanly() {
        val storeFile = File(tempFolder.root, "layouts_v1.json")
        val repo = LayoutRepository(storeFile)
        try {
            val copy1 = repo.duplicateLayout(BuiltInPresets.XBOX)
            assertEquals("Xbox Copy", copy1.name)

            val copy2 = repo.duplicateLayout(BuiltInPresets.XBOX)
            assertEquals("Xbox Copy 2", copy2.name)

            // Duplicating an existing copy strips trailing "Copy N" instead of producing "Xbox Copy 2 Copy"
            val copy3 = repo.duplicateLayout(copy2)
            assertEquals("Xbox Copy 3", copy3.name)

            // Direct rename persists and refuses blank names
            assertNull(repo.renameUserLayout(copy2.id, "   "))
            val renamed = repo.renameUserLayout(copy2.id, "Tournament Pad")
            assertEquals("Tournament Pad", renamed?.name)
            assertEquals("Tournament Pad", repo.findById(copy2.id)?.name)

            // Built-in preset cannot be renamed
            assertNull(repo.renameUserLayout(BuiltInPresets.XBOX.id, "Hacked"))
        } finally {
            repo.close()
        }
    }

    @Test
    fun layoutImportSanitizesInvalidControlFieldsAndCapsControlsAt64() {
        val rawControls = buildList {
            add(
                ControlElement.Stick(
                    id = " ",
                    cx = -5.0f,
                    cy = 9.0f,
                    width = 0.001f,
                    height = 50.0f,
                    side = StickSide.LEFT,
                    throwRadius = 9.0f,
                    deadzone = 0.99f
                )
            )
            add(
                ControlElement.TurboButton(
                    id = "turbo_bad",
                    cx = 0.5f,
                    cy = 0.5f,
                    width = 0.12f,
                    height = 0.12f,
                    button = GamepadButton.SOUTH,
                    rateHz = 500,
                    label = "   "
                )
            )
            add(
                ControlElement.Touchpad(
                    id = "tp_bad",
                    cx = 0.5f,
                    cy = 0.2f,
                    width = 0.3f,
                    height = 0.2f,
                    label = "",
                    pulseDurationMs = -100L
                )
            )
            // Add 70 extra buttons so total = 73 > TouchRouter.MAX_CONTROLS (64)
            for (i in 0 until 70) {
                add(
                    ControlElement.Button(
                        id = "btn_$i",
                        cx = 0.5f,
                        cy = 0.5f,
                        width = 0.1f,
                        height = 0.1f,
                        button = GamepadButton.SOUTH,
                        label = "A"
                    )
                )
            }
        }
        val oversized = GamepadLayout(
            id = BuiltInPresets.XBOX.id, // built-in ID collision
            name = "   ",
            isBuiltIn = true,
            opacity = 0.0f,
            controls = rawControls
        )
        // Encode directly bypassing sanitizeUserLayout to simulate hostile external JSON
        val hostileJson = LayoutJsonCodec.json.encodeToString(GamepadLayout.serializer(), oversized)

        val decoded = LayoutJsonCodec.decodeExport(hostileJson).getOrThrow()
        assertFalse(decoded.isBuiltIn)
        assertEquals("Custom Layout", decoded.name)
        assertEquals(GamepadLayout.MIN_OPACITY, decoded.opacity, 0.001f)
        assertEquals(TouchRouter.MAX_CONTROLS, decoded.controls.size)

        val stick = decoded.controls[0] as ControlElement.Stick
        assertEquals("ctrl_0", stick.id)
        assertEquals(0f, stick.cx, 0.001f)
        assertEquals(1f, stick.cy, 0.001f)
        assertTrue(stick.width in 0.04f..1.0f)
        assertTrue(stick.height in 0.04f..1.0f)
        assertTrue(stick.throwRadius in 0.05f..0.35f)
        assertEquals(0.45f, stick.deadzone!!, 0.001f)

        val turbo = decoded.controls[1] as ControlElement.TurboButton
        assertEquals(ControlElement.TurboButton.MAX_RATE_HZ, turbo.rateHz)
        assertEquals("Turbo", turbo.label)

        val touchpad = decoded.controls[2] as ControlElement.Touchpad
        assertEquals(ControlElement.Touchpad.MIN_PULSE_MS, touchpad.pulseDurationMs)
        assertEquals("Touchpad", touchpad.label)

        // Empty and >2 MB payloads are rejected gracefully
        assertTrue(LayoutJsonCodec.decodeExport("   ").isFailure)
        assertTrue(LayoutJsonCodec.decodeExport("a".repeat(2 * 1024 * 1024 + 1)).isFailure)
    }
}
