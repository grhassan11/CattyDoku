package com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSize
import com.tm.meow.sudoku.puzzle.domain.ads.NativeAdSlotState
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedLoadState
import com.tm.meow.sudoku.puzzle.ui.ads.NativeAdSlot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import com.tm.meow.sudoku.puzzle.domain.sudoku.model.SudokuTier
import com.tm.meow.sudoku.puzzle.ui.components.Button3D
import com.tm.meow.sudoku.puzzle.ui.components.ChunkyDialog
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry.buttonContent
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry.buttonFace
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry.buttonLip
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.components.Confetti
import com.tm.meow.sudoku.puzzle.ui.components.DialogScrim
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.OverlayNames
import com.tm.meow.sudoku.puzzle.ui.components.PillButton
import com.tm.meow.sudoku.puzzle.ui.components.StatusBarIconsEffect
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.screens.game.LoseScreenLayout
import com.tm.meow.sudoku.puzzle.ui.screens.game.StatChip
import com.tm.meow.sudoku.puzzle.ui.screens.game.WinScreenLayout
import com.tm.meow.sudoku.puzzle.ui.screens.game.rememberAnimationsEnabled
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors
import kotlinx.coroutines.delay

/** Scrim + centred white card. Taps inside the card never reach the scrim. [onScrimTap] null = not dismissible by tap. */
@Composable
internal fun DialogCard(
    title: String,
    onScrimTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    scrimColor: androidx.compose.ui.graphics.Color = GameColors.Scrim,
    lightStatusIcons: Boolean = false,
    behind: @Composable () -> Unit = {},
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    DialogScrim(Modifier.semantics { paneTitle = title }, onClick = onScrimTap, scrimColor = scrimColor) {
        // Dark outcome scrim (win / game over): light status-bar icons, same as the Queens outcome dialogs. Restored on dismiss.
        if (lightStatusIcons) StatusBarIconsEffect()
        behind()
        val absorb = remember { MutableInteractionSource() }
        Column(
            modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .background(GameColors.Card, RoundedCornerShape(28.dp))
                .clickable(interactionSource = absorb, indication = null, onClick = {})
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/**
 * False for the first [ARM_DELAY_MS] after the dialog appears. The last digit tap on the pad can be followed by a second
 * tap just as the win / game-over card pops up; ignoring buttons briefly stops that from triggering "Next puzzle"
 * (and with it an interstitial) by accident.
 */
@Composable
internal fun rememberInputArmed(): Boolean {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(ARM_DELAY_MS)
        armed = true
    }
    return armed
}

private const val ARM_DELAY_MS = 700L

@Composable
internal fun DialogTitle(text: String, color: Color = GameColors.Title) {
    Text(
        text,
        color = color,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FredokaFamily,
        textAlign = TextAlign.Center,
    )
}

@Composable
internal fun DialogBody(text: String, color: Color = GameColors.Body) {
    Text(text, color = color, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
}

/**
 * "Restart <tier>?" - chunky dialog (same [ChunkyDialog] as the App Language picker). Restart = tier PLAY-button colours
 * (HARD = standard orange, like the entry card), Keep playing = Brown (GameColors.Wordmark). Board stays dimmed behind.
 */
@Composable
internal fun SudokuRestartDialog(
    tier: SudokuTier,
    tierName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title = stringResource(R.string.sudoku_restart_title, tierName)
    ChunkyDialog(
        title = title,
        onDismiss = onDismiss,
        closeDescription = stringResource(R.string.reward_dialog_close),
        analyticsName = OverlayNames.SUDOKU_RESTART_DIALOG,
        actions = {
            DialogActionButton(
                text = stringResource(R.string.sudoku_restart_confirm),
                onClick = onConfirm,
                analyticsId = "restart_confirm",
                style = ButtonStyle.Primary,
                faceColor = if (tier == SudokuTier.HARD) Color.Unspecified else tier.buttonFace(),
                lipColor = if (tier == SudokuTier.HARD) Color.Unspecified else tier.buttonLip(),
                contentColor = if (tier == SudokuTier.HARD) ButtonStyle.Primary.content else tier.buttonContent(),
            )
            Spacer(Modifier.height(10.dp))
            DialogActionButton(
                text = stringResource(R.string.sudoku_keep_playing),
                onClick = onDismiss,
                analyticsId = "keep_playing",
                style = ButtonStyle.Green,
                // Brown (app brown token GameColors.Wordmark); lip = same hue, 25% darker. White label ~6:1 on face.
                faceColor = GameColors.Wordmark,
                lipColor = androidx.compose.ui.graphics.lerp(GameColors.Wordmark, Color.Black, 0.25f),
                contentColor = Color.White,
            )
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconImage(R.drawable.ic_reloading, size = 44.dp, tint = LocalSudokuTierTheme.current.accentStrong)
            Spacer(Modifier.height(10.dp))
            DialogBody(stringResource(R.string.sudoku_restart_body))
        }
    }
}

/** Full-width [Button3D] with PillButton's label look and optional face / lip / label overrides (tier colours). */
@Composable
private fun DialogActionButton(
    text: String,
    onClick: () -> Unit,
    style: ButtonStyle,
    contentColor: Color,
    faceColor: Color = Color.Unspecified,
    lipColor: Color = Color.Unspecified,
    analyticsId: String? = null,
) {
    val shadowed = contentColor == Color.White
    Button3D(
        onClick = onClick,
        analyticsId = analyticsId,
        modifier = Modifier.fillMaxWidth(),
        style = style,
        horizontalPadding = 16.dp,
        faceColor = faceColor,
        lipColor = lipColor,
    ) {
        Text(
            text,
            color = contentColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FredokaFamily,
            maxLines = 1,
            textAlign = TextAlign.Center,
            style = if (shadowed) {
                TextStyle(shadow = Shadow(Color(0x80000000), Offset(0f, 2f), 3.5f))
            } else {
                TextStyle.Default
            },
        )
    }
}

@Composable
internal fun SudokuWinDialog(
    win: SudokuWinUi,
    onNext: () -> Unit,
    onDone: () -> Unit,
    nativeReserved: Boolean = false,
    nativeSlot: NativeAdSlotState = NativeAdSlotState.Hidden,
    nativeSize: NativeAdSize = NativeAdSize.SMALL,
) {
    val title = stringResource(R.string.sudoku_win_title)
    val armed = rememberInputArmed()
    val message = stringResource(
        when {
            win.mistakes == 0 && win.hintsUsed == 0 -> R.string.win_message_perfect
            win.mistakes >= 3 -> R.string.win_message_tough
            else -> R.string.sudoku_win_message_good
        },
    )
    // Same entry motion as the Levels outcome overlay (fade + scale in).
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(260)),
    ) {
        // Same screen as Levels "Level Completed" (shared WinScreenLayout): ribbon, mascot, score count-up, stat chips, Home + Next.
        WinScreenLayout(
            headline = title,
            message = message,
            mascotRes = IconArt.mascotFor(win.score),
            mascotDescription = stringResource(R.string.win_mascot_description),
            score = win.score,
            stats = {
                StatChip(
                    label = stringResource(R.string.win_stat_time),
                    value = win.timeText,
                    iconRes = null,
                    description = stringResource(R.string.win_stat_time_description, win.timeText),
                )
                StatChip(
                    label = stringResource(R.string.win_stat_mistakes),
                    value = win.mistakes.toString(),
                    iconRes = R.drawable.ic_heart_filled,
                    iconTint = GameColors.Conflict,
                    description = stringResource(R.string.win_stat_mistakes_description, win.mistakes),
                )
                StatChip(
                    label = stringResource(R.string.win_stat_hints),
                    value = win.hintsUsed.toString(),
                    iconRes = R.drawable.ic_hint,
                    description = stringResource(R.string.win_stat_hints_description, win.hintsUsed),
                )
            },
            ctaText = stringResource(R.string.sudoku_win_next),
            onCta = onNext,
            confetti = rememberAnimationsEnabled(null),
            inputArmed = armed,
            bottomAd = if (nativeReserved && nativeSlot.reservesSlot) ({ NativeAdSlot(nativeSlot, nativeSize) }) else null,
        )
    }
}

/**
 * Out of hearts. Top red "Watch Ad to Continue" (rewarded: +1 heart, same game) only when [onWatchRevive] != null
 * (rewarded allowed); inert while the ad loads / a request is in flight, "Try Again" after a load failure.
 * Then Restart (same puzzle, fresh board) and Quit. The reward is granted by the caller only on the earned-reward result.
 */
@Composable
internal fun SudokuGameOverDialog(
    mistakes: Int,
    onRestart: () -> Unit,
    onQuit: () -> Unit,
    onWatchRevive: (() -> Unit)? = null,
    rewardedLoad: RewardedLoadState = RewardedLoadState.IDLE,
    rewardedBusy: Boolean = false,
    onRetryRewardedLoad: () -> Unit = {},
) {
    val title = stringResource(R.string.sudoku_over_title)
    val armed = rememberInputArmed()
    val resources = LocalContext.current.resources
    // Same screen as Levels "Out of lives" (shared LoseScreenLayout): sad-cat hero, revive CTA, Home + Restart row.
    LoseScreenLayout(
        title = title,
        message = resources.getQuantityString(R.plurals.sudoku_over_body, mistakes, mistakes),
        heroDescription = stringResource(R.string.sudoku_over_hero_description),
        reviveDescription = stringResource(R.string.sudoku_over_watch_ad_description),
        reviveLabel = stringResource(R.string.lose_watch_ad),
        homeLabel = stringResource(R.string.sudoku_over_home),
        retryLabel = stringResource(R.string.sudoku_over_restart),
        onRetry = onRestart,
        onHome = onQuit,
        onWatchRevive = onWatchRevive,
        rewardedLoad = rewardedLoad,
        rewardedBusy = rewardedBusy,
        onRetryRewardedLoad = onRetryRewardedLoad,
        inputArmed = armed,
    )
}
