package com.tm.meow.sudoku.puzzle.ui.screens.game

import com.tm.meow.sudoku.puzzle.domain.model.Pos
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** What the board gesture layer asks the ViewModel to do. */
sealed interface BoardAction {
    /** Single tap: toggle X. Fires immediately (no waiting for a possible second tap). */
    data class Tap(val pos: Pos) : BoardAction

    /**
     * Second tap on the same cell inside the window: place a cat (replaces the X the first tap made)
     * or, on a cat, remove it.
     */
    data class DoubleTap(val pos: Pos) : BoardAction

    /** Swipe path (first cell decides MARK vs ERASE, engine side). Always 2+ distinct cells. */
    data class Drag(val path: List<Pos>) : BoardAction
}

/** Drag mode as the UI predicts it for the live preview (the engine decides for real). */
enum class DragIntent { MARK, ERASE }

/**
 * Pure tap / double-tap / swipe resolver. No Compose, no Android: the pointer layer feeds it cell
 * positions and timestamps, it returns [BoardAction]s.
 *
 * Tap vs double-tap ambiguity (MEMORY.md): a tap acts at once ([BoardAction.Tap] on release). If the
 * next press lands on the SAME cell within [doubleTapWindowMs] of the previous tap's release, that
 * gesture becomes [BoardAction.DoubleTap]. So a double-tap = X toggle, then cat placement over it.
 * A completed double-tap resets the chain, so a third quick tap is a fresh tap.
 *
 * A gesture becomes a swipe the moment the pointer enters a cell other than the one it started on.
 */
class BoardGestureResolver(private val doubleTapWindowMs: Long = DEFAULT_DOUBLE_TAP_WINDOW_MS) {

    private var start: Pos? = null
    private var downAtMs: Long = 0L
    private var current: Pos? = null
    private var dragging = false
    private val path = ArrayList<Pos>()

    private var lastTapPos: Pos? = null
    private var lastTapUpMs: Long = 0L

    /** Finger down on [pos]. Ignored gestures: call [cancel] or simply never call [end]. */
    fun begin(pos: Pos, downMs: Long) {
        start = pos
        current = pos
        downAtMs = downMs
        dragging = false
        path.clear()
    }

    /**
     * Finger now over [pos]. Returns the swipe path so far once the gesture is a swipe, else null.
     * Skipped cells (fast finger) are filled in so a stroke never leaves holes.
     */
    fun move(pos: Pos): List<Pos>? {
        val cur = current ?: return null
        val s = start ?: return null
        if (pos != cur) {
            if (!dragging) {
                dragging = true
                path.clear()
                path.add(s)
            }
            for (cell in cellsBetween(cur, pos)) if (path.lastOrNull() != cell) path.add(cell)
            current = pos
        }
        return if (dragging) path.toList() else null
    }

    /** Finger up. Returns the resolved action, or null when nothing started. */
    fun end(upMs: Long): BoardAction? {
        val s = start ?: return null
        val action: BoardAction = if (dragging) {
            lastTapPos = null
            BoardAction.Drag(path.toList())
        } else {
            val prev = lastTapPos
            if (prev == s && downAtMs - lastTapUpMs <= doubleTapWindowMs) {
                lastTapPos = null
                BoardAction.DoubleTap(s)
            } else {
                lastTapPos = s
                lastTapUpMs = upMs
                BoardAction.Tap(s)
            }
        }
        reset()
        return action
    }

    /** Gesture aborted (second pointer, lifecycle). Breaks any tap chain. */
    fun cancel() {
        lastTapPos = null
        reset()
    }

    private fun reset() {
        start = null
        current = null
        dragging = false
        path.clear()
    }

    companion object {
        const val DEFAULT_DOUBLE_TAP_WINDOW_MS = 300L

        /** Cells on the straight line from [a] (exclusive) to [b] (inclusive). */
        fun cellsBetween(a: Pos, b: Pos): List<Pos> {
            val dr = b.row - a.row
            val dc = b.col - a.col
            val steps = max(abs(dr), abs(dc))
            if (steps == 0) return emptyList()
            return List(steps) { i ->
                val t = (i + 1).toFloat() / steps
                Pos((a.row + dr * t).roundToInt(), (a.col + dc * t).roundToInt())
            }
        }

        /** Predicted drag mode from the first cell's mark; null = a drag from a cat does nothing. */
        fun dragIntentFor(firstCellMark: CellMarkUi): DragIntent? = when (firstCellMark) {
            CellMarkUi.EMPTY -> DragIntent.MARK
            CellMarkUi.X -> DragIntent.ERASE
            CellMarkUi.CAT -> null
        }

        /** Flat indices of the cells a drag of [intent] over [path] would change (for the live preview). */
        fun previewIndices(board: BoardUi, path: List<Pos>, intent: DragIntent?): Set<Int> {
            if (intent == null) return emptySet()
            val from = if (intent == DragIntent.MARK) CellMarkUi.EMPTY else CellMarkUi.X
            val out = LinkedHashSet<Int>()
            for (p in path) {
                if (p.row !in 0 until board.size || p.col !in 0 until board.size) continue
                val cell = board.cell(p.row, p.col)
                if (cell.mark == from && !cell.locked) out.add(p.row * board.size + p.col)
            }
            return out
        }
    }
}

/** Layout numbers for the board, in dp as plain floats (pure, testable). */
data class BoardMetrics(
    val cardPaddingDp: Float,
    val gapDp: Float,
    val cellDp: Float,
    /** Opt-in (Levels game screen): card radius = cell radius + padding so card corners hug the corner cells. */
    val concentricCard: Boolean = false,
) {
    /** Side of the cell grid (cells + gaps), dp. */
    fun gridSideDp(size: Int): Float = cellDp * size + gapDp * (size - 1)

    /** Side of the whole board card (grid + padding both sides), dp. Single source for card width. */
    fun cardSideDp(size: Int): Float = gridSideDp(size) + 2 * cardPaddingDp
}

object BoardLayoutCalc {
    /** Visual cell floor (touch pitch incl. gap is a bit larger: the gap belongs to the hit area). */
    const val MIN_CELL_DP = 44f
    const val MAX_CELL_DP = 160f

    /** Levels game screen (compact) 4x4: fraction of the available side the board card uses. Tune here. */
    const val BOARD_4X4_SCALE = 0.8f
    private val PADDING_STEPS = floatArrayOf(12f, 8f, 4f)

    /** Outer card corner radius, dp: 24 up to 7x7, then -6 per size above 7 (8x8 = 18, 9x9 = 12). */
    fun cardCornerDp(size: Int): Float = (24f - 6f * (size - 7).coerceAtLeast(0)).coerceAtLeast(12f)

    /** Cell (coloured block) corner radius, dp. Tune here. Capped at [CELL_CORNER_MAX_FRACTION] of the cell side. */
    const val CELL_CORNER_DP = 14f
    const val CELL_CORNER_MAX_FRACTION = 0.35f

    /** Cell corner radius in px for a cell of [cellPx] side; [dpToPx] = density px per dp. */
    fun cellCornerPx(cellPx: Float, dpToPx: Float): Float =
        minOf(CELL_CORNER_DP * dpToPx, cellPx * CELL_CORNER_MAX_FRACTION)

    /** Top corner radius, dp: square (0) for 9x9+, otherwise same as [cardCornerDp]. */
    fun cardTopCornerDp(size: Int): Float = if (size >= 9) 0f else cardCornerDp(size)

    /** Cell corner radius in dp for a cell of [cellDp] side (same rule as [cellCornerPx] at 1 px/dp). */
    fun cellCornerDp(cellDp: Float): Float = minOf(CELL_CORNER_DP, cellDp * CELL_CORNER_MAX_FRACTION)

    /** Bottom card radius: concentric (cell radius + padding) when [BoardMetrics.concentricCard], else legacy [cardCornerDp]. */
    fun cardCornerDp(size: Int, m: BoardMetrics): Float =
        if (m.concentricCard) cellCornerDp(m.cellDp) + m.cardPaddingDp else cardCornerDp(size)

    /** Top card radius: square for 9x9+ (unchanged) and when opted in (Levels: the region tab sits flush on top); else legacy [cardTopCornerDp]. */
    fun cardTopCornerDp(size: Int, m: BoardMetrics): Float =
        if (size >= 9 || m.concentricCard) 0f else cardCornerDp(size, m)

    /**
     * Size the board from [availableWidthDp]. Prefers 12dp card padding and shrinks it (down to 4dp)
     * before letting cells fall under [MIN_CELL_DP]; on very narrow widths cells may still go lower.
     */
    fun metrics(availableWidthDp: Float, size: Int, compact: Boolean = false): BoardMetrics {
        require(size >= 1) { "size" }
        // Levels (compact) 4x4 only: shrink the board so the huge cells do not fill the whole width.
        val availableWidthDp = if (compact && size == 4) availableWidthDp * BOARD_4X4_SCALE else availableWidthDp
        val gap = if (size >= 6) 3f else 4f
        // compact (Levels game screen only): card padding == cell gap (border reads as another grid line), no stepping.
        val steps = if (compact) floatArrayOf(gap) else PADDING_STEPS
        var last = BoardMetrics(steps.last(), gap, 0f, compact)
        for (pad in steps) {
            val cell = (availableWidthDp - 2 * pad - gap * (size - 1)) / size
            last = BoardMetrics(pad, gap, cell.coerceIn(0f, MAX_CELL_DP), compact)
            if (cell >= MIN_CELL_DP) return last
        }
        return last
    }

    /**
     * Cell under a touch point inside a square grid of side [sidePx]. The grid is divided evenly, so
     * the gap between two cells belongs to one of them (no dead zones = built-in hit-slop).
     * Null outside the grid.
     */
    fun cellAt(x: Float, y: Float, sidePx: Float, size: Int): Pos? {
        if (sidePx <= 0f || x < 0f || y < 0f || x >= sidePx || y >= sidePx) return null
        val pitch = sidePx / size
        val col = (x / pitch).toInt().coerceIn(0, size - 1)
        val row = (y / pitch).toInt().coerceIn(0, size - 1)
        return Pos(row, col)
    }
}
