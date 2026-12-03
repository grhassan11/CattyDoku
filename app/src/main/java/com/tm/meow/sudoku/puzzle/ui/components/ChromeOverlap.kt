package com.tm.meow.sudoku.puzzle.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Height of the persistent bottom nav bar that the Home content extends UNDER (the shell lets the Home route draw down to the native ad's
 * top edge; the bar overlays its bottom part). 0 on every other destination. Home reads it to keep its sticky Daily card, trail band and
 * jump pill above the bar.
 */
val LocalNavBarOverlap = compositionLocalOf { 0.dp }
