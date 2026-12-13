package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.ClusterMember
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchRouterTest {
    @Test
    fun stickyBindingAndOverlapChordsWork() {
        val router = TouchRouter()
        val btnA = ResolvedControl(
            ControlElement.Button("a", 0.5f, 0.5f, 0.2f, 0.2f, GamepadButton.SOUTH, "A"),
            cx = 100f, cy = 100f, width = 40f, height = 40f
        )
        val btnB = ResolvedControl(
            ControlElement.Button("b", 0.5f, 0.5f, 0.2f, 0.2f, GamepadButton.EAST, "B"),
            cx = 100f, cy = 100f, width = 40f, height = 40f
        )
        val stick = ResolvedControl(
            ControlElement.Stick("ls", 0.2f, 0.5f, 0.2f, 0.2f, StickSide.LEFT),
            cx = 300f, cy = 100f, width = 100f, height = 100f
        )
        val controls = listOf(btnA, btnB, stick)

        // Finger 0 hits overlapping A + B
        assertTrue(router.onPointerDown(0, 100f, 100f, controls))
        assertTrue(router.lastChangeWasDigitalEdge)
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))
        assertTrue(router.currentState.isPressed(GamepadButton.EAST))

        // Sliding finger 0 outside visual button retains sticky press
        router.onPointerMove(0, 500f, 500f)
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))
        assertTrue(router.currentState.isPressed(GamepadButton.EAST))

        // Finger 1 hits stick and slides outside radius -> clamped to 1.0
        router.onPointerDown(1, 300f, 100f, controls)
        assertTrue(router.onPointerMove(1, 500f, 100f))
        assertEquals(1f, router.currentState.leftStickX, 0.01f)
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))

        // Releasing finger 0 clears A+B while finger 1 stick remains active
        assertTrue(router.onPointerUp(0))
        assertFalse(router.currentState.isPressed(GamepadButton.SOUTH))
        assertEquals(1f, router.currentState.leftStickX, 0.01f)

        // Reset clears all
        assertEquals(GamepadState.NEUTRAL, router.reset())
    }

    @Test
    fun fourSimultaneousFingersAndClusterThumbRollAndChordingWork() {
        val router = TouchRouter()
        val stick = ResolvedControl(
            ControlElement.Stick("ls", 0.2f, 0.5f, 0.2f, 0.2f, StickSide.LEFT),
            cx = 100f, cy = 200f, width = 100f, height = 100f
        )
        val lt = ResolvedControl(
            ControlElement.Trigger("lt", 0.1f, 0.1f, 0.2f, 0.1f, TriggerSide.LEFT, "LT"),
            cx = 100f, cy = 50f, width = 100f, height = 40f
        )
        val r1 = ResolvedControl(
            ControlElement.Button("r1", 0.9f, 0.2f, 0.2f, 0.1f, GamepadButton.R1, "R1"),
            cx = 900f, cy = 100f, width = 100f, height = 40f
        )
        val cluster = ResolvedControl(
            ControlElement.Cluster(
                id = "face",
                cx = 0.8f, cy = 0.5f, width = 0.3f, height = 0.3f,
                members = listOf(
                    ClusterMember(GamepadButton.SOUTH, "A", 0f, 0.32f, 0.17f),
                    ClusterMember(GamepadButton.EAST, "B", 0.32f, 0f, 0.17f),
                    ClusterMember(GamepadButton.WEST, "Y", 0f, -0.32f, 0.17f),
                    ClusterMember(GamepadButton.NORTH, "X", -0.32f, 0f, 0.17f)
                )
            ),
            cx = 800f, cy = 300f, width = 200f, height = 200f
        )
        val controls = listOf(stick, lt, r1, cluster)
        router.setControls(controls)

        // 4 simultaneous fingers: LS + LT + R1 + Face South
        router.onPointerDown(0, 100f, 160f) // LS up
        router.onPointerDown(1, 100f, 50f)  // LT
        router.onPointerDown(2, 900f, 100f) // R1
        router.onPointerDown(3, 800f, 364f) // Face South

        assertTrue(router.currentState.leftStickY < -0.5f)
        assertEquals(1f, router.currentState.leftTrigger, 0.01f)
        assertTrue(router.currentState.isPressed(GamepadButton.R1))
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))

        // Batched move: roll finger 3 from South -> East on face cluster + deflect stick further
        assertTrue(router.updatePointerPosition(0, 100f, 100f))
        assertTrue(router.updatePointerPosition(3, 864f, 300f))
        assertTrue(router.commitPointerMoves())
        assertTrue(router.lastChangeWasDigitalEdge)
        assertEquals(-1f, router.currentState.leftStickY, 0.01f)
        assertFalse(router.currentState.isPressed(GamepadButton.SOUTH))
        assertTrue(router.currentState.isPressed(GamepadButton.EAST))

        // 5th finger chords Face Top (Y / BTN_Y Bit 4) simultaneously on the same cluster
        router.onPointerDown(4, 800f, 236f)
        assertTrue(router.currentState.isPressed(GamepadButton.EAST))
        assertTrue(router.currentState.isPressed(GamepadButton.WEST))
    }

    @Test
    fun duplicateButtonsAndSticksTrackActiveStatePerControlInstance() {
        val router = TouchRouter()
        val a1 = ResolvedControl(
            ControlElement.Button("a1", 0.2f, 0.5f, 0.12f, 0.12f, GamepadButton.SOUTH, "A"),
            cx = 200f, cy = 400f, width = 80f, height = 80f
        )
        val a2 = ResolvedControl(
            ControlElement.Button("a2", 0.8f, 0.5f, 0.12f, 0.12f, GamepadButton.SOUTH, "A"),
            cx = 800f, cy = 400f, width = 80f, height = 80f
        )
        val ls1 = ResolvedControl(
            ControlElement.Stick("ls1", 0.3f, 0.7f, 0.2f, 0.2f, StickSide.LEFT),
            cx = 300f, cy = 700f, width = 100f, height = 100f
        )
        val ls2 = ResolvedControl(
            ControlElement.Stick("ls2", 0.6f, 0.7f, 0.2f, 0.2f, StickSide.LEFT),
            cx = 600f, cy = 700f, width = 100f, height = 100f
        )
        router.setControls(listOf(a1, a2, ls1, ls2), 1920f, 1080f)

        // Pressing a1 lights ONLY index 0, not duplicate index 1
        assertTrue(router.onPointerDown(0, 200f, 400f))
        assertTrue(router.isControlActive(0))
        assertFalse(router.isControlActive(1))
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))

        // Pressing duplicate a2 while a1 is held still signals visual change so a2 highlights independently
        assertTrue(router.onPointerDown(1, 800f, 400f))
        assertTrue(router.isControlActive(0))
        assertTrue(router.isControlActive(1))
        assertTrue(router.lastVisualStateChanged)
        assertFalse(router.lastHidStateChanged)

        // Dragging ls1 deflects ONLY index 2, not duplicate ls2 (index 3)
        router.onPointerDown(2, 300f, 700f)
        router.onPointerMove(2, 350f, 700f)
        assertTrue(router.getControlStickX(2) > 0.9f)
        assertEquals(0f, router.getControlStickX(3), 0.001f)
        assertTrue(router.isControlActive(2))
        assertFalse(router.isControlActive(3))
    }

    @Test
    fun tappingOutsideVisibleClusterButtonsDoesNotTriggerPhantomPress() {
        val router = TouchRouter()
        val face = io.github.pilarpaladin.easypad.model.BuiltInPresets.XBOX.controls
            .filterIsInstance<ControlElement.Cluster>()
            .first { it.id == "face_cluster" }
        val center = io.github.pilarpaladin.easypad.ui.editor.EditorGeometry
            .createGroupControls("center_quad", asCluster = true, 1920f, 1080f)
            .single() as ControlElement.Cluster

        val rcFace = ResolvedControl(face, cx = 800f, cy = 400f, width = 320f, height = 320f)
        val rcCenter = ResolvedControl(center, cx = 400f, cy = 200f, width = 300f, height = 220f)
        router.setControls(listOf(rcFace, rcCenter), 1920f, 1080f)

        // Empty outer corners of face_cluster bounding box (inside box, outside all 4 button circles)
        assertFalse(router.onPointerDown(0, 800f + 145f, 400f + 145f))
        assertFalse(router.onPointerDown(1, 800f - 145f, 400f - 145f))
        // Dead center of face_cluster (gap outside all 4 button circles) on initial tap
        assertFalse(router.onPointerDown(2, 800f, 400f))
        assertEquals(GamepadState.NEUTRAL, router.currentState)

        // Empty bottom-left and bottom-right corners of center_cluster
        assertFalse(router.onPointerDown(3, 400f - 130f, 200f + 95f))
        assertFalse(router.onPointerDown(4, 400f + 130f, 200f + 95f))
        assertEquals(GamepadState.NEUTRAL, router.currentState)

        // Tapping directly inside South button still works and rolls across gap to East
        val southY = 400f + 0.32f * 320f
        assertTrue(router.onPointerDown(5, 800f, southY))
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))
        assertTrue(router.onPointerMove(5, 800f + 0.32f * 320f, 400f))
        assertFalse(router.currentState.isPressed(GamepadButton.SOUTH))
        assertTrue(router.currentState.isPressed(GamepadButton.EAST))
    }
}
