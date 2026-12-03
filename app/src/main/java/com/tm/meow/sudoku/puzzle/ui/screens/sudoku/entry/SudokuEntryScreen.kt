package com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier
import com.tm.meow.sudoku.puzzle.ui.components.Button3D
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.components.DownsampledIconImage
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.PillButton
import com.tm.meow.sudoku.puzzle.ui.components.ShadowedIcon
import com.tm.meow.sudoku.puzzle.ui.components.LocalNavBarOverlap
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.cappedSp
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

private val CardShape = RoundedCornerShape(20.dp)
private val ContentMaxWidth = 420.dp

/** Display name of a tier. Shared with the game screen (P3b). */
@StringRes
internal fun SudokuTier.labelRes(): Int = when (this) {
    SudokuTier.EASY -> R.string.sudoku_tier_easy
    SudokuTier.MEDIUM -> R.string.sudoku_tier_medium
    SudokuTier.HARD -> R.string.sudoku_tier_hard
    SudokuTier.EXPERT -> R.string.sudoku_tier_expert
    SudokuTier.MASTER -> R.string.sudoku_tier_master
    SudokuTier.EXTREME -> R.string.sudoku_tier_extreme
}

/** Dot colour of a tier (default gameplay palette, not per biome). */
internal fun SudokuTier.dotColor(): Color = when (this) {
    SudokuTier.EASY -> GameColors.CtaGreenFace
    SudokuTier.MEDIUM -> GameColors.CtaBlueFace
    SudokuTier.HARD -> GameColors.Primary
    SudokuTier.EXPERT -> GameColors.DailyPink
    SudokuTier.MASTER -> GameColors.region(6)
    SudokuTier.EXTREME -> GameColors.Coral
}

/**
 * Sudoku entry. Stateless: state + lambdas only. Scrolling content (one card per difficulty, each with its own PLAY that starts a new
 * game at that tier; locked tiers are dimmed + disabled; then the stats card), then CONTINUE (only with a saved game) above the persistent
 * bottom nav bar + native ad (hosted by AppNavHost).
 */
@Composable
fun SudokuEntryScreen(
    state: SudokuEntryUiState,
    snackbarHostState: SnackbarHostState,
    onPlayTier: (SudokuTier) -> Unit,
    onContinue: () -> Unit,
    onConfirmNewGame: () -> Unit,
    onDismissConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tierName = stringResource(state.selected.labelRes())
    // Nav bar overlaps the bottom of this screen (background runs under it): keep the buttons above it.
    val navBarOverlap = LocalNavBarOverlap.current
    Box(modifier.fillMaxSize().background(GameColors.ScreenBackground)) {
        // The persistent nav bar + native ad live below the NavHost (AppNavHost), which owns the bottom inset: top + side insets only.
        val contentInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        Column(Modifier.fillMaxSize()) {
          Column(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(contentInsets)) {
            Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                // Store / Settings live in the bottom nav bar. Title centred; system back still pops to Home.
                Header(Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp).height(48.dp))
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DifficultyCards(state, onPlayTier, Modifier.widthIn(max = ContentMaxWidth))
                StatsCard(state, tierName, Modifier.widthIn(max = ContentMaxWidth))
            }
            if (state.canContinue) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp + navBarOverlap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Button3D(
                        onClick = onContinue,
                        modifier = Modifier.fillMaxWidth().widthIn(max = ContentMaxWidth),
                        style = ButtonStyle.Pink,
                        horizontalPadding = 10.dp,
                        totalHeight = 74.dp,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PillText(stringResource(R.string.sudoku_continue), cappedSp(20f), ButtonStyle.Pink.content, shadow = true)
                            PillText(
                                stringResource(R.string.sudoku_continue_detail, state.continueTimer.orEmpty(), tierName),
                                cappedSp(13f),
                                ButtonStyle.Pink.content,
                                shadow = true,
                            )
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp + navBarOverlap))
            }
          }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .padding(top = 16.dp, start = 16.dp, end = 16.dp),
        )
        if (state.confirmNewGame) {
            ConfirmNewGameDialog(tierName, onConfirmNewGame, onDismissConfirm)
        }
    }
}

@Composable
private fun PillText(
    text: String,
    size: androidx.compose.ui.unit.TextUnit,
    color: Color,
    shadow: Boolean,
    maxLines: Int = 1,
) {
    Text(
        text,
        color = color,
        fontSize = size,
        fontWeight = FontWeight.Bold,
        fontFamily = FredokaFamily,
        maxLines = maxLines,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        style = if (shadow) {
            androidx.compose.ui.text.TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), androidx.compose.ui.geometry.Offset(0f, 2f), 3f),
            )
        } else {
            androidx.compose.ui.text.TextStyle.Default
        },
    )
}

@Composable
private fun Header(modifier: Modifier = Modifier) {
    Row(
        modifier.semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconImage(R.drawable.nav_sudoku, size = 40.dp)
        Spacer(Modifier.width(8.dp))
        // Two lines (first space becomes a line break); fixed sp (no scaling) so 2 lines always fit the 48dp row.
        Text(
            stringResource(R.string.sudoku_entry_title).replaceFirst(' ', '\n'),
            modifier = Modifier.weight(1f, fill = false),
            color = GameColors.Title,
            fontSize = 18.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FredokaFamily,
            textAlign = TextAlign.Start,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DifficultyCards(
    state: SudokuEntryUiState,
    onPlayTier: (SudokuTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.sudoku_choose_difficulty),
            modifier = Modifier.padding(start = 4.dp).semantics { heading() },
            color = GameColors.Title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FredokaFamily,
        )
        state.rows.forEach { row -> TierCard(row, onPlay = { onPlayTier(row.tier) }) }
    }
}

/** One difficulty: dot + name + grid size (+ lock and wins counter when locked) and its own PLAY. Locked = dimmed, button has no click. */
@Composable
private fun TierCard(row: SudokuTierRowUi, onPlay: () -> Unit) {
    val name = stringResource(row.tier.labelRes())
    val size = stringResource(R.string.sudoku_grid_size, row.gridSize)
    val play = stringResource(R.string.level_sheet_play)
    val semanticsModifier = if (row.locked) {
        val locked = stringResource(R.string.sudoku_tier_locked_description, name, size, row.winsHave, row.winsNeeded)
        Modifier.clearAndSetSemantics {
            contentDescription = locked
            disabled()
        }
    } else {
        Modifier
    }
    Surface(Modifier.fillMaxWidth(), shape = CardShape, color = GameColors.Card, shadowElevation = 1.dp) {
        Row(
            Modifier
                .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)
                .then(semanticsModifier)
                .alpha(if (row.locked) 0.55f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(12.dp).background(row.tier.dotColor(), CircleShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    name,
                    color = GameColors.Title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FredokaFamily,
                    maxLines = 1,
                )
                Text(size, color = GameColors.Body, fontSize = 13.sp)
            }
            if (row.locked) {
                // Lock + wins counter as one group, just left of the (disabled) PLAY, centred on it.
                // bottom padding = the button's 5dp lip, so the group centres on the button FACE.
                Row(
                    Modifier.padding(bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconImage(R.drawable.ic_lock, size = 16.dp, tint = GameColors.Body)
                    Text(
                        stringResource(R.string.sudoku_unlock_counter, row.winsHave, row.winsNeeded),
                        modifier = Modifier
                            .background(GameColors.Disabled, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        color = GameColors.Body,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            val style = if (row.locked) ButtonStyle.Locked else ButtonStyle.Primary
            Button3D(
                onClick = onPlay,
                style = style,
                horizontalPadding = 14.dp,
                totalHeight = 44.dp,
                lipHeight = 5.dp,
                enabled = !row.locked,
                contentDescription = if (row.locked) null else "$play, $name, $size",
            ) {
                // Button3D's content slot is a Row (8dp spacing): play triangle on the left, then the label; both in the style's content colour.
                ShadowedIcon(R.drawable.ic_play, size = 14.dp, tint = style.content, shadowAlpha = 0.5f, shadowOffsetY = 2.dp, shadowBlur = 3.dp)
                PillText(play, cappedSp(16f), style.content, shadow = true)
            }
        }
    }
}

@Composable
private fun StatsCard(state: SudokuEntryUiState, tierName: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = CardShape, color = GameColors.Card, shadowElevation = 1.dp) {
        val stats = state.stats
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DownsampledIconImage(IconArt.Trophy, size = 40.dp)
            if (stats == null) {
                Column {
                    Text(
                        stringResource(R.string.sudoku_stats_empty_title),
                        color = GameColors.Title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FredokaFamily,
                    )
                    Text(stringResource(R.string.sudoku_stats_empty_body), color = GameColors.Body, fontSize = 14.sp)
                }
            } else {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.sudoku_stats_title, tierName),
                        color = GameColors.Title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FredokaFamily,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatCell(stringResource(R.string.sudoku_stat_best_time), stats.bestTime)
                        StatCell(stringResource(R.string.sudoku_stat_best_score), stats.bestScore.toString())
                        StatCell(stringResource(R.string.sudoku_stat_wins), stats.wins.toString())
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    Column {
        Text(label, color = GameColors.StatCardLabel, fontSize = 12.sp)
        Text(value, color = GameColors.StatCardValue, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = FredokaFamily)
    }
}

@Composable
private fun ConfirmNewGameDialog(tierName: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = CardShape, color = GameColors.Card, shadowElevation = 6.dp) {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.sudoku_new_game_confirm_title),
                    color = GameColors.Title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FredokaFamily,
                    textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(R.string.sudoku_new_game_confirm_body, tierName),
                    color = GameColors.Body,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                )
                PillButton(
                    text = stringResource(R.string.sudoku_new_game_confirm_yes),
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth(),
                    style = ButtonStyle.Pink,
                )
                PillButton(
                    text = stringResource(R.string.sudoku_new_game_confirm_no),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    filled = false,
                )
            }
        }
    }
}
