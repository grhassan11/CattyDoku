package com.tm.meow.sudoku.puzzle.ui.screens.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.ads.RewardedLoadState
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.components.CatIcon
import com.tm.meow.sudoku.puzzle.ui.components.DialogScrim
import com.tm.meow.sudoku.puzzle.ui.components.HintBulb
import com.tm.meow.sudoku.puzzle.domain.model.PieceSkin
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.MouseIcon
import com.tm.meow.sudoku.puzzle.ui.components.OverlayNames
import com.tm.meow.sudoku.puzzle.ui.components.PillButton
import com.tm.meow.sudoku.puzzle.ui.components.UiScreenScope
import com.tm.meow.sudoku.puzzle.ui.components.rememberLoggedClick
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/**
 * "Need one?" dialog opened by tapping an EMPTY booster (play badge). Two CTAs: watch a rewarded video for +1 free, or the
 * Shop ([onStore] navigates to it on the matching pack section). Stateless: load state and busy come in,
 * taps go out. The reward CTA is tappable whenever online: the tap shows the "Warming up your rewards" / "Loading ad..." dialog
 * (AdsViewModel) while the booster unit finishes loading, then the ad; an ad that cannot load still grants the reward. It is
 * inert only offline or while a request is in flight. [onRetryLoad] is kept for call-site compatibility (the tap itself retries a failed load).
 */
@Composable
internal fun BoosterAdDialog(
    booster: Booster,
    load: RewardedLoadState,
    busy: Boolean,
    pieceSkin: PieceSkin,
    onWatch: () -> Unit,
    onRetryLoad: () -> Unit,
    onStore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val copy = boosterCopy(booster, pieceSkin.word())
    val title = stringResource(copy.title)
    val closeDescription = stringResource(R.string.reward_dialog_close)
    BackHandler(onBack = onDismiss)
    val scrimClick = rememberLoggedClick(onDismiss, "scrim_dismiss", OverlayNames.BOOSTER_AD_DIALOG)

    UiScreenScope(OverlayNames.BOOSTER_AD_DIALOG) {
    DialogScrim(Modifier.semantics { paneTitle = title }, onClick = scrimClick) {
        val absorb = remember { MutableInteractionSource() }
        Column(
            Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .background(GameColors.Card, RoundedCornerShape(28.dp))
                // Taps inside the card must not reach the scrim (which dismisses).
                .clickable(interactionSource = absorb, indication = null, onClick = {})
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Box(
                    Modifier
                        .size(48.dp)
                        .semantics { contentDescription = closeDescription }
                        .clickable(onClick = rememberLoggedClick(onDismiss, "close")),
                    contentAlignment = Alignment.Center,
                ) {
                    IconImage(R.drawable.ic_close, size = 20.dp, tint = GameColors.Body)
                }
            }
            when (booster) {
                Booster.CAT -> {
                    val set = pieceSkin.set
                    if (set != null) IconImage(IconArt.animalFor(set, pieceSkin.boosterIndex), size = 72.dp)
                    else CatIcon(size = 72.dp)
                }
                Booster.HINT -> HintBulb(size = 72.dp)
                Booster.MOUSE -> MouseIcon(size = 72.dp)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                color = GameColors.Title,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(copy.subtitle),
                color = GameColors.Body,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))

            val offline = load == RewardedLoadState.OFFLINE
            val ready = !offline && !busy // any load state: the tap loads (loading dialog) then shows
            PillButton(
                text = stringResource(R.string.reward_watch_video), // offline: visible but disabled (helper text below)
                onClick = { if (ready) onWatch() },
                leadingIconRes = R.drawable.ic_watch_ad,
                iconShadow = true,
                textSize = 18.sp,
                horizontalPadding = 16.dp,
                style = if (ready) ButtonStyle.Red else ButtonStyle.Locked,
                modifier = Modifier.fillMaxWidth(),
                analyticsId = if (ready) "watch_ad" else null, // offline / busy: inert
            )
            if (offline) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.reward_internet_required),
                    color = GameColors.Body,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(10.dp))
            PillButton(
                text = stringResource(copy.store),
                onClick = onStore,
                textSize = 18.sp,
                horizontalPadding = 16.dp,
                style = ButtonStyle.Primary,
                modifier = Modifier.fillMaxWidth(),
                analyticsId = "store",
            )
            Spacer(Modifier.height(4.dp))
        }
    }
    }
}

private class BoosterCopy(val title: Int, val subtitle: Int, val store: Int)

private fun boosterCopy(booster: Booster, word: PieceWord): BoosterCopy = when (booster) {
    Booster.CAT -> BoosterCopy(PieceWording.rewardTitle(word), PieceWording.rewardSubtitle(word), PieceWording.rewardStore(word))
    Booster.HINT -> BoosterCopy(R.string.reward_hint_title, R.string.reward_hint_subtitle, R.string.reward_hint_store)
    Booster.MOUSE -> BoosterCopy(R.string.reward_mouse_title, R.string.reward_mouse_subtitle, R.string.reward_mouse_store)
}
