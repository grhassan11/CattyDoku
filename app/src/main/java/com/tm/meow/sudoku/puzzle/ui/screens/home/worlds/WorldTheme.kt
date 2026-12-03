package com.tm.meow.sudoku.puzzle.ui.screens.home.worlds

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.model.WorldRules

/** Level node state on the Home map. */
enum class NodeState { Done, Current, Locked }

/**
 * Per-world skin. [bgRes] / [nodeRes] = the world's backdrop bitmap and level-node art (drawable-nodpi);
 * [accent] = glow ring + PLAY tag + trail progress tint; path* = trail; banner* = world-name pill + Game surface tint;
 * [starPlate] = deep ink of the world (road outline, tail label, dark Game surface); [calm] = wash over the backdrop;
 * [lightStatusBarIcons] = dark backdrop (road + Game surfaces switch to their dark variants).
 */
@Immutable
class WorldTheme internal constructor(
    val name: String,
    @DrawableRes val bgRes: Int,
    @DrawableRes val nodeRes: Int,
    val accent: Color,
    val pathColor: Color,
    val pathStitch: Color,
    val bgTint: Color,
    val bannerA: Color,
    val bannerB: Color,
    /** Deep ink colour of the world; text / outlines on it need >= 3:1 on any backdrop. */
    val starPlate: Color,
    /** Wash over the backdrop bitmap: tones down busy detail behind nodes and stars. */
    val calm: Color,
    /** True = dark backdrop: system-bar-style light ink on dark surfaces. Bright worlds keep dark ink. */
    val lightStatusBarIcons: Boolean = false,
) {
    /**
     * World-name pill on Home, soft world tint: fill = [bannerA] blended 18% into white (alpha .92), text = [bannerB]
     * pulled 70% toward the dark [starPlate] (>= 5:1 on the fill), border = [bannerA] 35% toward white.
     */
    val pillFill: Color get() = lerp(Color.White, bannerA.copy(alpha = 1f), 0.18f).copy(alpha = 0.92f)
    val pillText: Color get() = lerp(bannerB.copy(alpha = 1f), starPlate.copy(alpha = 1f), 0.7f)
    val pillBorder: Color get() = lerp(bannerA.copy(alpha = 1f), Color.White, 0.35f)

    /**
     * Level-node number pill ink (stroke + digits): [accent] with the same hue/saturation, HSV value cut to 60% (~40% darker),
     * then stepped down further (x0.85, max 6 times) until it reaches >= 4.5:1 against [fill]. Light accents (yellow, orange) need the extra steps.
     */
    fun numberInk(fill: Color): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(accent.copy(alpha = 1f).toArgb(), hsv)
        hsv[2] *= 0.6f
        var ink = Color(android.graphics.Color.HSVToColor(hsv))
        var steps = 0
        while (contrastOf(ink, fill) < 4.5f && steps < 6) {
            hsv[2] *= 0.85f
            ink = Color(android.graphics.Color.HSVToColor(hsv))
            steps++
        }
        return ink
    }
}

private fun contrastOf(a: Color, b: Color): Float {
    val l1 = a.luminance()
    val l2 = b.luminance()
    return (maxOf(l1, l2) + 0.05f) / (minOf(l1, l2) + 0.05f)
}

@Suppress("LongParameterList")
private fun env(
    name: String,
    @DrawableRes bg: Int,
    @DrawableRes node: Int,
    accent: Long,
    path: Long,
    tint: Long,
    bannerA: Long,
    bannerB: Long,
    plate: Long,
    calm: Long,
    calmAlpha: Float,
    dark: Boolean = false,
) = WorldTheme(
    name = name,
    bgRes = bg,
    nodeRes = node,
    accent = Color(accent),
    pathColor = Color(path),
    pathStitch = Color.White.copy(alpha = 0.9f),
    bgTint = Color(tint),
    bannerA = Color(bannerA),
    bannerB = Color(bannerB),
    starPlate = Color(plate).copy(alpha = 0.9f),
    calm = Color(calm).copy(alpha = calmAlpha),
    lightStatusBarIcons = dark,
)

/**
 * The 14 authored worlds, in play order. Index = [WorldRules.themeIndex] (world number - 1, cycling). Order is fixed so
 * look-alike backdrops are never adjacent. Names are English only (not localized), shown on the Home world label.
 */
object WorldThemes {
    private val Themes: List<WorldTheme> = listOf(
        env(
            "Blossom Cat Cottage", R.drawable.env_blossom_cat_cottage_bg, R.drawable.env_blossom_cat_cottage_node,
            accent = 0xFFE8508B, path = 0xFFFFE9F1, tint = 0xFFFFEEF4, bannerA = 0xFFFF8FB8, bannerB = 0xFFC2477A,
            plate = 0xFF4E1D35, calm = 0xFFFFF0F5, calmAlpha = 0.25f,
        ),
        env(
            "Cozy Living Room", R.drawable.env_cozy_living_room_bg, R.drawable.env_cozy_living_room_node,
            accent = 0xFFE07A2F, path = 0xFFF6E7CF, tint = 0xFFFFF3E0, bannerA = 0xFFF0A860, bannerB = 0xFFB5651D,
            plate = 0xFF4A2F1E, calm = 0xFFFFF3E0, calmAlpha = 0.28f,
        ),
        env(
            "Starry Observatory", R.drawable.env_starry_observatory_bg, R.drawable.env_starry_observatory_node,
            accent = 0xFFFFD166, path = 0xFF8E98D8, tint = 0xFF1F2547, bannerA = 0xFF5B6CE0, bannerB = 0xFF2B3790,
            plate = 0xFF10143A, calm = 0xFF0B0F33, calmAlpha = 0.22f, dark = true,
        ),
        env(
            "Zen Bamboo Garden", R.drawable.env_zen_bamboo_garden_bg, R.drawable.env_zen_bamboo_garden_node,
            accent = 0xFFE9742B, path = 0xFFEAF2D8, tint = 0xFFEAF6DC, bannerA = 0xFF6CC24A, bannerB = 0xFF2F7A3E,
            plate = 0xFF1F4A22, calm = 0xFFEAF6DC, calmAlpha = 0.28f,
        ),
        env(
            "Boba Cafe", R.drawable.env_boba_cafe_bg, R.drawable.env_boba_cafe_node,
            accent = 0xFFE0457F, path = 0xFFF3E1D3, tint = 0xFFF6E8DC, bannerA = 0xFFB98562, bannerB = 0xFF7A4A36,
            plate = 0xFF3B2430, calm = 0xFFF6E8DC, calmAlpha = 0.28f,
        ),
        env(
            "Sushi Pagoda Garden", R.drawable.env_sushi_pagoda_garden_bg, R.drawable.env_sushi_pagoda_garden_node,
            accent = 0xFF14B8A6, path = 0xFFFFE6C8, tint = 0xFFFFEAD6, bannerA = 0xFFF28B4B, bannerB = 0xFFB5441A,
            plate = 0xFF4A2412, calm = 0xFFFFE6D0, calmAlpha = 0.25f,
        ),
        env(
            "Donut Garden", R.drawable.env_donut_garden_bg, R.drawable.env_donut_garden_node,
            accent = 0xFF3BA7D9, path = 0xFFFFE8F2, tint = 0xFFFFEAF3, bannerA = 0xFFFF7BAA, bannerB = 0xFFC93C7B,
            plate = 0xFF5A1B38, calm = 0xFFFFEAF3, calmAlpha = 0.25f,
        ),
        env(
            "Royal Purple Palace", R.drawable.env_royal_purple_palace_bg, R.drawable.env_royal_purple_palace_node,
            accent = 0xFFFFC857, path = 0xFFEFE2FA, tint = 0xFFF1E9FB, bannerA = 0xFFA066E0, bannerB = 0xFF6C3BB0,
            plate = 0xFF331A55, calm = 0xFFF1E9FB, calmAlpha = 0.25f,
        ),
        env(
            "Golden Coin Garden", R.drawable.env_golden_coin_garden_bg, R.drawable.env_golden_coin_garden_node,
            accent = 0xFFD6405A, path = 0xFFFFF6CC, tint = 0xFFFFF7D6, bannerA = 0xFFE8B923, bannerB = 0xFF8A6A0B,
            plate = 0xFF3F3508, calm = 0xFFFFF7D6, calmAlpha = 0.28f,
        ),
        env(
            "Knitting Nook", R.drawable.env_knitting_nook_bg, R.drawable.env_knitting_nook_node,
            accent = 0xFF7C4DDB, path = 0xFFFFE6EE, tint = 0xFFFBE9F1, bannerA = 0xFFE07AA8, bannerB = 0xFF9A3F78,
            plate = 0xFF4A1F45, calm = 0xFFFBE9F1, calmAlpha = 0.25f,
        ),
        env(
            "Treasure Vault", R.drawable.env_treasure_vault_bg, R.drawable.env_treasure_vault_node,
            accent = 0xFFFFC857, path = 0xFFE8DDF5, tint = 0xFFEFE6F8, bannerA = 0xFF8E6AD0, bannerB = 0xFF5A3A9A,
            plate = 0xFF2A1445, calm = 0xFFEFE6F8, calmAlpha = 0.25f,
        ),
        env(
            "Sunset Cat Playroom", R.drawable.env_sunset_cat_playroom_bg, R.drawable.env_sunset_cat_playroom_node,
            accent = 0xFFF08A24, path = 0xFFF0E4F5, tint = 0xFFF3E9F7, bannerA = 0xFFB48AD8, bannerB = 0xFF7A4FA8,
            plate = 0xFF3A2250, calm = 0xFFF3E9F7, calmAlpha = 0.25f,
        ),
        env(
            "Macaron Cafe", R.drawable.env_macaron_cafe_bg, R.drawable.env_macaron_cafe_node,
            accent = 0xFF14B8A6, path = 0xFFFFEEF3, tint = 0xFFFFF0F5, bannerA = 0xFFF59BBB, bannerB = 0xFFC2507F,
            plate = 0xFF5A2A3E, calm = 0xFFFFF0F5, calmAlpha = 0.30f,
        ),
        env(
            "Moonlit Cat Haven", R.drawable.env_moonlit_cat_haven_bg, R.drawable.env_moonlit_cat_haven_node,
            accent = 0xFFFFD166, path = 0xFFB9A3E8, tint = 0xFF2A1A4A, bannerA = 0xFF8A5FD0, bannerB = 0xFF4B2E8A,
            plate = 0xFF1C0F36, calm = 0xFF120A2A, calmAlpha = 0.22f, dark = true,
        ),
    )

    init {
        check(Themes.size == WorldRules.THEME_COUNT) { "theme table must hold ${WorldRules.THEME_COUNT} worlds" }
    }

    fun forThemeIndex(index: Int): WorldTheme = Themes[Math.floorMod(index, Themes.size)]

    fun forLevel(level: Int): WorldTheme = Themes[WorldRules.themeIndex(level)]
}
