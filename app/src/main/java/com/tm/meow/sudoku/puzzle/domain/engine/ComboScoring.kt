package com.tm.meow.sudoku.puzzle.domain.engine

/**
 * Streak-combo bonus for correct placements. Pure, no Android imports.
 *
 * [streak] = consecutive clean correct placements INCLUDING the one being scored (1 = first). Points per cat:
 * 100, 120, 150, 180, 210, 240, 270, 300 (capped from the 8th on). Bonus = points - base.
 *
 * Rules (enforced by the caller, see GameViewModel.applyStep):
 * - a wrong placement resets the streak to 0;
 * - hint / cat booster / starter cats never earn or break a streak (they place no scored cat);
 * - undo keeps the streak and refunds nothing (same as base score: rewarded cells stay rewarded), so only a
 *   cell's FIRST correct placement earns a bonus and undo + replace cannot farm points.
 */
object ComboScoring {
    const val BASE_POINTS = 100
    private const val STEP = 30
    private const val FIRST_STEP = 20
    const val MAX_BONUS = 200

    /** Extra points on top of [BASE_POINTS] for a placement that reaches [streak] (<= 1 -> 0). */
    fun bonusFor(streak: Int): Int =
        if (streak <= 1) 0 else (FIRST_STEP + (streak - 2) * STEP).coerceAtMost(MAX_BONUS)

    /** Total points of that placement. */
    fun pointsFor(streak: Int): Int = BASE_POINTS + bonusFor(streak)
}
