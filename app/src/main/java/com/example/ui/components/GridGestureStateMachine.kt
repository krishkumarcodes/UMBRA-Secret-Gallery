package com.example.ui.components

import kotlin.math.hypot

enum class GridGesturePhase {
    IDLE,
    PENDING_HOLD,
    PEEKING,
    DRAG_SELECTING,
    SCROLL_OR_CANCELLED
}

enum class GridGestureCommand {
    NONE,
    OPEN_ITEM,
    SHOW_PEEK,
    FADE_PEEK_AND_START_DRAG_SELECT,
    DISMISS_PEEK,
    START_DRAG_SELECT,
    UPDATE_DRAG_SELECT
}

/**
 * Pure, deterministic state machine for §3 grid gestures:
 * - Finger down starts 280ms hold timer (both normal & selection mode)
 * - Ignore touches within 16dp of left/right edges and within right fast-scroller zone (28dp)
 * - Lift < 280ms without >10dp move -> tap (OPEN_ITEM / toggle)
 * - Move > 10dp before 280ms -> cancel hold timer and allow normal grid scroll
 * - Hold >= 280ms without move:
 *   - Normal mode: SHOW_PEEK; lift -> DISMISS_PEEK (nothing selected); move > 14dp -> FADE_PEEK_AND_START_DRAG_SELECT (80ms fade + enter selection + drag select)
 *   - Selection mode: START_DRAG_SELECT immediately (no preview); move updates drag range
 */
data class GridGestureMachineState(
    val phase: GridGesturePhase = GridGesturePhase.IDLE,
    val startX: Float = 0f,
    val startY: Float = 0f,
    val anchorId: Long? = null,
    val selectionModeAtDown: Boolean = false
)

object GridGestureStateMachine {
    const val HOLD_TIMEOUT_MS = 280L
    const val PEEK_TO_SELECT_FADE_MS = 80L
    const val SCROLL_SLOP_DP = 10f
    const val PEEK_TO_DRAG_DP = 14f
    const val EDGE_BACK_GUARD_DP = 16f
    const val FAST_SCROLLER_GUARD_DP = 28f

    fun isInsideEdgeGuard(
        x: Float,
        viewportWidth: Float,
        leftGuardPx: Float,
        rightGuardPx: Float
    ): Boolean {
        if (viewportWidth <= 0f) return false
        return x < leftGuardPx || x > (viewportWidth - rightGuardPx)
    }

    fun onDown(
        x: Float,
        y: Float,
        hitId: Long?,
        viewportWidth: Float,
        leftGuardPx: Float,
        rightGuardPx: Float,
        selectionMode: Boolean
    ): GridGestureMachineState {
        if (hitId == null || isInsideEdgeGuard(x, viewportWidth, leftGuardPx, rightGuardPx)) {
            return GridGestureMachineState(phase = GridGesturePhase.IDLE)
        }
        return GridGestureMachineState(
            phase = GridGesturePhase.PENDING_HOLD,
            startX = x,
            startY = y,
            anchorId = hitId,
            selectionModeAtDown = selectionMode
        )
    }

    fun onMove(
        state: GridGestureMachineState,
        x: Float,
        y: Float,
        pointerCount: Int,
        scrollSlopPx: Float,
        peekToDragPx: Float
    ): Pair<GridGestureMachineState, GridGestureCommand> {
        if (pointerCount >= 2) {
            val cmd = if (state.phase == GridGesturePhase.PEEKING) GridGestureCommand.DISMISS_PEEK else GridGestureCommand.NONE
            return state.copy(phase = GridGesturePhase.SCROLL_OR_CANCELLED) to cmd
        }
        val dist = hypot(x - state.startX, y - state.startY)
        return when (state.phase) {
            GridGesturePhase.PENDING_HOLD -> {
                if (dist > scrollSlopPx) {
                    state.copy(phase = GridGesturePhase.SCROLL_OR_CANCELLED) to GridGestureCommand.NONE
                } else {
                    state to GridGestureCommand.NONE
                }
            }
            GridGesturePhase.PEEKING -> {
                if (dist > peekToDragPx) {
                    state.copy(phase = GridGesturePhase.DRAG_SELECTING) to GridGestureCommand.FADE_PEEK_AND_START_DRAG_SELECT
                } else {
                    state to GridGestureCommand.NONE
                }
            }
            GridGesturePhase.DRAG_SELECTING -> {
                state to GridGestureCommand.UPDATE_DRAG_SELECT
            }
            GridGesturePhase.IDLE,
            GridGesturePhase.SCROLL_OR_CANCELLED -> state to GridGestureCommand.NONE
        }
    }

    fun onHoldTimeout(state: GridGestureMachineState): Pair<GridGestureMachineState, GridGestureCommand> {
        if (state.phase != GridGesturePhase.PENDING_HOLD) {
            return state to GridGestureCommand.NONE
        }
        return if (state.selectionModeAtDown) {
            state.copy(phase = GridGesturePhase.DRAG_SELECTING) to GridGestureCommand.START_DRAG_SELECT
        } else {
            state.copy(phase = GridGesturePhase.PEEKING) to GridGestureCommand.SHOW_PEEK
        }
    }

    fun onUp(state: GridGestureMachineState): Pair<GridGestureMachineState, GridGestureCommand> {
        val cmd = when (state.phase) {
            GridGesturePhase.PENDING_HOLD -> GridGestureCommand.OPEN_ITEM
            GridGesturePhase.PEEKING -> GridGestureCommand.DISMISS_PEEK
            GridGesturePhase.IDLE,
            GridGesturePhase.DRAG_SELECTING,
            GridGesturePhase.SCROLL_OR_CANCELLED -> GridGestureCommand.NONE
        }
        return GridGestureMachineState(phase = GridGesturePhase.IDLE) to cmd
    }
}
