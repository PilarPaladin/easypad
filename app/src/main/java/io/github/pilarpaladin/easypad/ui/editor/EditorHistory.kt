package io.github.pilarpaladin.easypad.ui.editor

import io.github.pilarpaladin.easypad.model.GamepadLayout

/**
 * Pure gesture-coalesced Undo/Redo history stack for the Visual Layout Editor.
 * - Discrete actions (nudge, remove, add, ungroup, label edit, toggle) record 1 step immediately.
 * - Continuous pointer gestures (drag, handle resize, pinch) snapshot once at gesture start and
 *   commit a single coalesced step on release when the layout actually changed.
 */
class EditorHistory(private val maxEntries: Int = 50) {
    private val undoStack = ArrayDeque<GamepadLayout>()
    private val redoStack = ArrayDeque<GamepadLayout>()
    private var pendingGestureSnapshot: GamepadLayout? = null

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoDepth: Int get() = undoStack.size
    val redoDepth: Int get() = redoStack.size

    fun reset() {
        undoStack.clear()
        redoStack.clear()
        pendingGestureSnapshot = null
    }

    /** Records a discrete change (from [before] to [after]). No-op if identical. */
    fun recordDiscreteChange(before: GamepadLayout, after: GamepadLayout) {
        if (before == after) return
        pushUndo(before)
        redoStack.clear()
    }

    /** Captures baseline snapshot before a continuous drag/resize/pinch gesture begins. */
    fun beginGesture(current: GamepadLayout) {
        if (pendingGestureSnapshot == null) {
            pendingGestureSnapshot = current
        }
    }

    /** Commits one coalesced Undo entry if [finalLayout] differs from the gesture baseline. */
    fun endGesture(finalLayout: GamepadLayout) {
        val start = pendingGestureSnapshot ?: return
        pendingGestureSnapshot = null
        if (start != finalLayout) {
            pushUndo(start)
            redoStack.clear()
        }
    }

    fun undo(current: GamepadLayout): GamepadLayout? {
        pendingGestureSnapshot = null
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        if (redoStack.size > maxEntries) {
            redoStack.removeFirst()
        }
        return prev
    }

    fun redo(current: GamepadLayout): GamepadLayout? {
        pendingGestureSnapshot = null
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        pushUndo(current)
        return next
    }

    private fun pushUndo(snapshot: GamepadLayout) {
        undoStack.addLast(snapshot)
        if (undoStack.size > maxEntries) {
            undoStack.removeFirst()
        }
    }
}
