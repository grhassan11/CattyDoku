package com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier
import com.tm.meow.sudoku.puzzle.ui.components.AdBadgeRed
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.rememberLoggedClick
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry.cardIconRes
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry.labelRes
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/** Icon button (back, help, restart). Visible circle = [size]; touch target always >= 48 dp; ripple clipped to visible circle. */
@Composable
internal fun CircleButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    plain: Boolean = false,
    size: Dp = 48.dp,
    /** Stable button id for `btn_click`; null = this tap already logs its own event (or is not tracked). */
    analyticsId: String? = null,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val loggedClick = rememberLoggedClick(onClick, analyticsId)
    Box(
        modifier
            .size(maxOf(size, 48.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = loggedClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .then(if (plain) Modifier else Modifier.shadow(2.dp, CircleShape))
                .clip(CircleShape)
                .then(if (plain) Modifier else Modifier.background(GameColors.Card))
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

internal val TopBarButtonSize = 38.dp

/** Back, tier title (glossy tier icon + name, e.g. "Expert"), help, restart. [n] kept for call-site compat; no longer shown. */
@Composable
internal fun SudokuTopBar(
    tier: SudokuTier,
    n: Int,
    onBack: () -> Unit,
    onHelp: () -> Unit,
    onRestart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = stringResource(tier.labelRes())
    val theme = LocalSudokuTierTheme.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CircleButton(stringResource(R.string.sudoku_back), onBack, size = TopBarButtonSize) {
            IconImage(R.drawable.ic_back, size = 18.dp, tint = theme.ink)
        }
        Row(
            Modifier.weight(1f).padding(start = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconImage(tier.cardIconRes(), size = 28.dp)
            Box(Modifier.width(8.dp))
            Text(
                name,
                modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                color = theme.title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FredokaFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CircleButton(stringResource(R.string.sudoku_help), onHelp, size = TopBarButtonSize) {
            Text("?", color = theme.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FredokaFamily)
        }
        Box(Modifier.width(8.dp))
        CircleButton(stringResource(R.string.sudoku_restart), onRestart, size = TopBarButtonSize, analyticsId = "restart") {
            IconImage(R.drawable.ic_reloading, size = 18.dp, tint = theme.ink)
        }
    }
}

/** Score / Time (+ pause circle) / Mistakes (hearts). */
@Composable
internal fun SudokuStatsRow(
    score: Int,
    timeText: String,
    paused: Boolean,
    canPause: Boolean,
    hearts: Int,
    maxHearts: Int,
    onPauseToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalSudokuTierTheme.current
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatColumn(Modifier.weight(1.0f)) {
            StatValue(
                R.drawable.ic_sudoku_stat_score,
                score.toString(),
                stringResource(R.string.sudoku_score_description, score),
            )
        }
        // Wider than the others: the clock text + 48 dp pause target must fit at large font scales.
        StatColumn(Modifier.weight(1.75f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                StatValue(
                    R.drawable.ic_sudoku_stat_time,
                    timeText,
                    stringResource(R.string.sudoku_time_description, timeText),
                )
                val pauseDescription = stringResource(if (paused) R.string.sudoku_resume else R.string.sudoku_pause)
                val pauseClick = rememberLoggedClick(onPauseToggle, if (paused) "resume" else null)
                Box(
                    Modifier
                        .size(width = 48.dp, height = 40.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canPause, role = Role.Button, onClick = pauseClick) // pause logs game_pause in the VM; resume logs btn_click
                        .semantics { contentDescription = pauseDescription }
                        .alpha(if (canPause) 1f else 0.4f),
                    contentAlignment = Alignment.Center,
                ) {
                    IconImage(
                        if (paused) R.drawable.ic_sudoku_play_filled else R.drawable.ic_sudoku_pause_filled,
                        size = 30.dp,
                        tint = theme.ink,
                    )
                }
            }
        }
        val heartsDescription = stringResource(R.string.sudoku_hearts_description, hearts, maxHearts)
        StatColumn(Modifier.weight(1.0f)) {
            Row(
                Modifier.height(40.dp).clearAndSetSemantics { contentDescription = heartsDescription },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                repeat(maxHearts) { i ->
                    IconImage(
                        R.drawable.ic_sudoku_heart_glossy,
                        modifier = Modifier.alpha(if (i < hearts) 1f else 0.25f),
                        size = 24.dp,
                    )
                }
            }
        }
    }
}

/** Label-less stat cell (no container): meaning is carried by each value node's contentDescription (score / time / hearts). */
@Composable
private fun StatColumn(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxHeight()
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        content()
    }
}

/** sp value that scales with the system font size, but never past [maxScale] (fixed-width slots: clock, pad keys). */
@Composable
internal fun cappedSp(base: Float, maxScale: Float = FONT_SCALE_CAP): TextUnit {
    val scale = LocalDensity.current.fontScale
    return (base * minOf(scale, maxScale) / scale).sp
}

internal const val FONT_SCALE_CAP = 1.15f

@Composable
private fun StatValue(@DrawableRes iconRes: Int, text: String, description: String) {
    val theme = LocalSudokuTierTheme.current
    Row(
        Modifier.height(40.dp).clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconImage(iconRes, size = 22.dp)
        Text(
            text,
            color = theme.ink,
            fontSize = cappedSp(22f),
            fontWeight = FontWeight.Medium,
            fontFamily = FredokaFamily,
            maxLines = 1,
        )
    }
}

/** Undo / Notes (ON badge) / Erase / Hint (stock badge, play glyph at 0). */
@Composable
internal fun SudokuActionRow(
    inputEnabled: Boolean,
    canUndo: Boolean,
    canErase: Boolean,
    notesMode: Boolean,
    hintCharges: Int,
    onUndo: () -> Unit,
    onToggleNotes: () -> Unit,
    onErase: () -> Unit,
    onHint: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
        ToolButton(
            label = stringResource(R.string.sudoku_undo),
            description = stringResource(R.string.sudoku_undo_description),
            iconRes = R.drawable.ic_sudoku_game_undo,
            tintIcon = false,
            enabled = canUndo,
            onClick = onUndo,
        )
        ToolButton(
            label = stringResource(R.string.sudoku_notes),
            description = stringResource(if (notesMode) R.string.sudoku_notes_on_description else R.string.sudoku_notes_off_description),
            iconRes = R.drawable.ic_sudoku_game_notes,
            tintIcon = false,
            enabled = inputEnabled,
            active = notesMode,
            badge = if (notesMode) {
                { BadgeText(stringResource(R.string.sudoku_notes_on)) }
            } else {
                null
            },
            onClick = onToggleNotes,
            analyticsId = "notes_toggle",
        )
        ToolButton(
            label = stringResource(R.string.sudoku_erase),
            description = stringResource(R.string.sudoku_erase_description),
            iconRes = R.drawable.ic_sudoku_game_erase,
            tintIcon = false,
            enabled = canErase,
            onClick = onErase,
        )
        ToolButton(
            label = stringResource(R.string.sudoku_hint),
            description = if (hintCharges > 0) {
                stringResource(R.string.sudoku_hint_description, hintCharges)
            } else {
                stringResource(R.string.sudoku_hint_none_description)
            },
            iconRes = R.drawable.ic_hint,
            tintIcon = false,
            enabled = inputEnabled,
            badgeColor = AdBadgeRed,
            badge = {
                if (hintCharges > 0) {
                    BadgeText(hintCharges.toString())
                } else {
                    IconImage(R.drawable.ic_watch_ad, size = 10.dp, tint = Color.White)
                }
            },
            onClick = onHint,
        )
    }
}

@Composable
private fun BadgeText(text: String) {
    // No font padding + trimmed line box so the glyph sits on the exact centre of the badge.
    Text(
        text,
        color = Color.White,
        fontSize = 11.sp,
        lineHeight = 11.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        style = BadgeTextStyle,
    )
}

private val BadgeTextStyle = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.Both,
    ),
)

@Composable
private fun ToolButton(
    label: String,
    description: String,
    @DrawableRes iconRes: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    badgeColor: Color? = null,
    badge: (@Composable () -> Unit)? = null,
    /** false for full-colour art (the hint bulb): it keeps its own colours instead of the tier ink. */
    tintIcon: Boolean = true,
    /** `btn_click` id; null = the tap already logs its own event, or is a board edit (not tracked). */
    analyticsId: String? = null,
) {
    val theme = LocalSudokuTierTheme.current
    val loggedClick = rememberLoggedClick(onClick, analyticsId)
    Column(
        modifier
            .width(76.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = loggedClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 64.dp, height = 58.dp)) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .size(52.dp)
                    .shadow(if (active) 0.dp else 2.dp, CircleShape)
                    .background(if (active) theme.accentStrong else GameColors.Card, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val tint = if (active) Color.White else theme.ink
                IconImage(iconRes, size = if (tintIcon) 26.dp else 32.dp, tint = tint.takeIf { tintIcon })
            }
            if (badge != null) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-2).dp)
                        .defaultMinSize20()
                        .background(badgeColor ?: theme.accentStrong, RoundedCornerShape(50))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) { badge() }
            }
        }
        Text(
            label,
            color = if (active) theme.accentStrong else theme.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

private fun Modifier.defaultMinSize20(): Modifier = this.then(Modifier.widthIn(min = 20.dp).height(20.dp))

/** N keys, digit on top and what is left of it below. A key is dimmed and inert when all N are placed. */
@Composable
internal fun SudokuNumberPad(
    keys: List<SudokuPadKeyUi>,
    inputEnabled: Boolean,
    onDigit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap: Dp = if (keys.size > 6) 4.dp else 8.dp
    val theme = LocalSudokuTierTheme.current
    Row(
        modifier.fillMaxWidth().widthIn(max = (keys.size * 72).dp),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        keys.forEach { key ->
            val enabled = inputEnabled && key.enabled
            val description = stringResource(R.string.sudoku_pad_description, key.digit, key.remaining)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight() // height set by the parent (GameBlocks passes an exact height)
                    .alpha(if (key.enabled) 1f else 0.35f)
                    .shadow(1.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(theme.padFill)
                    .then(
                        if (theme.padBorderWidthDp > 0f) {
                            Modifier.border(theme.padBorderWidthDp.dp, theme.padBorder, RoundedCornerShape(14.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable(enabled = enabled, role = Role.Button) { onDigit(key.digit) }
                    .semantics(mergeDescendants = true) { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    key.digit.toString(),
                    color = SudokuColors.PlayerDigit,
                    fontSize = cappedSp(28f),
                    fontWeight = FontWeight.Bold,
                    fontFamily = FredokaFamily,
                    maxLines = 1,
                )
                Text(
                    key.remaining.toString(),
                    color = theme.inkSoft,
                    fontSize = cappedSp(12f),
                    maxLines = 1,
                )
            }
        }
    }
}
