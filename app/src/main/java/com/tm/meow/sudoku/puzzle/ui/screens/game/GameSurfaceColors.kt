package com.tm.meow.sudoku.puzzle.ui.screens.game

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import com.tm.meow.sudoku.puzzle.domain.model.WorldRules
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/**
 * Gameplay surface colours for one level's world. Colours only. Derived from the V1.6 10-world palette ([LegacyWorld]), decoupled from the Home map WorldTheme (14 envs).
 * Covers: screen background, board card, the rules strip + its 3 cards, top bar, lives pill and undo pill.
 * Booster buttons, ad strip, region (cell) colours and X marks are NOT part of this.
 * dark = dark world: surfaces are deep, text and icons light; the board card stays a light tint so region colours read.
 */
@Immutable
class GameSurfaceColors(
    val background: Color,
    val boardCard: Color,
    val ruleStrip: Color,
    val ruleCard: Color,
    val onSurface: Color,
    val buttonContainer: Color,
    val buttonContent: Color,
    val dark: Boolean,
    /** False = default look (daily, tutorial): the screen keeps the system status bar icons. */
    val themed: Boolean,
) {
    /** Drop-shadow colour for every gameplay card / button: this screen's background darkened (never plain black / grey). */
    val shadowColor: Color = lerp(background, Color.Black, SHADOW_DARKEN)

    companion object {
        /**
         * How far the background is pulled toward black for [shadowColor]. The platform multiplies the colour by its own low shadow alpha
         * (~4-19 %), so a mild darkening would be invisible; raise / lower here to tune every gameplay shadow at once.
         */
        const val SHADOW_DARKEN = 0.45f

        val Default = GameSurfaceColors(
            background = GameColors.ScreenBackground,
            boardCard = GameColors.Card,
            ruleStrip = GameColors.Card,
            ruleCard = GameColors.RuleCard,
            onSurface = GameColors.Body,
            buttonContainer = GameColors.Card,
            buttonContent = GameColors.Body,
            dark = false,
            themed = false,
        )

        /** Level <= 0 (daily) keeps Default. Boss levels use their world like any other. */
        fun forLevel(level: Int?): GameSurfaceColors {
            if (level == null || level <= 0) return Default
            return from(LegacyWorlds[(WorldRules.worldNumber(level) - 1) % LegacyWorlds.size])
        }

        private fun from(w: LegacyWorld): GameSurfaceColors {
            val plate = w.starPlate
            val tint = w.bgTint
            val accent = w.bannerA
            return if (w.dark) {
                val text = lerp(Color.White, accent, 0.10f)
                GameSurfaceColors(
                    background = plate,
                    boardCard = lerp(Color.White, accent, 0.14f),
                    ruleStrip = lerp(plate, Color.White, 0.12f),
                    ruleCard = lerp(plate, Color.White, 0.22f),
                    onSurface = text,
                    buttonContainer = lerp(plate, Color.White, 0.14f),
                    buttonContent = text,
                    dark = true,
                    themed = true,
                )
            } else {
                val text = lerp(w.bannerB, w.starPlate, 0.7f) // = old WorldTheme.pillText
                GameSurfaceColors(
                    background = tint,
                    boardCard = lerp(tint, Color.White, 0.75f),
                    ruleStrip = lerp(tint, Color.White, 0.70f),
                    ruleCard = lerp(tint, Color.White, 0.35f),
                    onSurface = text,
                    buttonContainer = lerp(tint, Color.White, 0.70f),
                    buttonContent = text,
                    dark = false,
                    themed = true,
                )
            }
        }
    }
}

/** V1.6 gameplay world palette (old WorldTheme fields). Cycle = world number mod 10; independent of WorldRules.THEME_COUNT. */
private class LegacyWorld(val bgTint: Color, val starPlate: Color, val bannerA: Color, val bannerB: Color, val dark: Boolean = false)

private val LegacyWorlds = listOf(
    LegacyWorld(GameColors.ScreenBackground, Color(0xFF4A2F1E), Color(0xFFF39522), Color(0xFFC96F0A)), // Cozy Parlor
    LegacyWorld(Color(0xFFEAF6DC), Color(0xFF1F4A22), Color(0xFF6CC24A), Color(0xFF3E9B3E)), // Sunny Garden
    LegacyWorld(Color(0xFFFFEAF2), Color(0xFF5A1B38), Color(0xFFFF7BAA), Color(0xFFE0457F)), // Candy Kitchen
    LegacyWorld(Color(0xFFFFF4D6), Color(0xFF0B4A55), Color(0xFF3BB8D0), Color(0xFF1C8FAA)), // Sandy Shore
    LegacyWorld(Color(0xFFFFEDD6), Color(0xFF4A2412), Color(0xFFE8873A), Color(0xFFB5531A)), // Autumn Alley
    LegacyWorld(Color(0xFFE3F1FA), Color(0xFF173F5C), Color(0xFF5AB4DD), Color(0xFF2F7FB0)), // Snow Cabin
    LegacyWorld(Color(0xFFEAF3EE), Color(0xFF1F4638), Color(0xFF4F8F79), Color(0xFF2F6552)), // Misty Forest
    LegacyWorld(Color(0xFFF1E9FB), Color(0xFF331A55), Color(0xFFA066E0), Color(0xFF6C3BB0), dark = true), // Berry Dusk
    LegacyWorld(Color(0xFFFFF1CF), Color(0xFF4A2B12), Color(0xFFB5733A), Color(0xFF7C4A22)), // Golden Library
    LegacyWorld(Color(0xFF1F2547), Color(0xFF10143A), Color(0xFF3B4BB5), Color(0xFF1B2358), dark = true), // Midnight Roof
)

/** Same geometry as [shadow], but tinted with [color] (use [GameSurfaceColors.shadowColor]) for both ambient and spot shadow. */
internal fun Modifier.tintedShadow(elevation: Dp, shape: Shape, color: Color, clip: Boolean = false): Modifier =
    shadow(elevation, shape, clip, ambientColor = color, spotColor = color)

/** Provided by GameScreen; BoardView falls back to Default (tutorial). */
val LocalGameSurface = compositionLocalOf { GameSurfaceColors.Default }
