package com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier

/** Glossy tier icon (drawable-nodpi, transparent bg). UI-layer mapping; domain stays Android-free. */
@DrawableRes
internal fun SudokuTier.cardIconRes(): Int = when (this) {
    SudokuTier.EASY -> R.drawable.ic_sudoku_tier_easy
    SudokuTier.MEDIUM -> R.drawable.ic_sudoku_tier_medium
    SudokuTier.HARD -> R.drawable.ic_sudoku_tier_hard
    SudokuTier.EXPERT -> R.drawable.ic_sudoku_tier_expert
    SudokuTier.MASTER -> R.drawable.ic_sudoku_tier_master
    SudokuTier.EXTREME -> R.drawable.ic_sudoku_tier_extreme
}

/** Pastel card surface per tier: green, light-blue, cream, lavender, periwinkle, pink. App has a single light palette (no dark scheme). */
internal fun SudokuTier.cardColor(): Color = when (this) {
    SudokuTier.EASY -> Color(0xFFE1F6D6)
    SudokuTier.MEDIUM -> Color(0xFFDAEEFB)
    SudokuTier.HARD -> Color(0xFFFFF0D4)
    SudokuTier.EXPERT -> Color(0xFFEBE0FA)
    SudokuTier.MASTER -> Color(0xFFDFE2FA)
    SudokuTier.EXTREME -> Color(0xFFFBDCDC)
}

/** PLAY/CONTINUE button face per tier (soft candy tones; white label contrast >= ~3.3:1 for the bold large label, amber uses a dark label). */
internal fun SudokuTier.buttonFace(): Color = when (this) {
    SudokuTier.EASY -> Color(0xFF43A047)
    SudokuTier.MEDIUM -> Color(0xFF3F8FE0)
    SudokuTier.HARD -> Color(0xFFFFC63D)
    SudokuTier.EXPERT -> Color(0xFFB160D6)
    SudokuTier.MASTER -> Color(0xFF6C7BD9)
    SudokuTier.EXTREME -> Color(0xFFE85A8F)
}

/** Darker 3D ledge under [buttonFace]. */
internal fun SudokuTier.buttonLip(): Color = when (this) {
    SudokuTier.EASY -> Color(0xFF2E7D32)
    SudokuTier.MEDIUM -> Color(0xFF2A6FBE)
    SudokuTier.HARD -> Color(0xFFE0A000)
    SudokuTier.EXPERT -> Color(0xFF8A3FB0)
    SudokuTier.MASTER -> Color(0xFF4B5AB8)
    SudokuTier.EXTREME -> Color(0xFFC23A6E)
}

/** Label/icon colour on the PLAY button: white everywhere except amber (dark brown, white fails there). */
internal fun SudokuTier.buttonContent(): Color =
    if (this == SudokuTier.HARD) Color(0xFF3E2723) else Color.White

/** Slightly deeper tint behind the icon (rounded-square tile). */
internal fun SudokuTier.tileColor(): Color = when (this) {
    SudokuTier.EASY -> Color(0xFFC9EDB8)
    SudokuTier.MEDIUM -> Color(0xFFBFE2F7)
    SudokuTier.HARD -> Color(0xFFFFE2A8)
    SudokuTier.EXPERT -> Color(0xFFDCC8F5)
    SudokuTier.MASTER -> Color(0xFFCBD0F5)
    SudokuTier.EXTREME -> Color(0xFFF8C4C4)
}
