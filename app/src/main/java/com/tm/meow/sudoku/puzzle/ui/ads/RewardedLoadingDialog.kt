package com.tm.meow.sudoku.puzzle.ui.ads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.components.OverlayNames
import com.tm.meow.sudoku.puzzle.ui.components.TrackOverlay
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors
import kotlinx.coroutines.delay

/** Texts alternate at this interval while the ad loads. */
private const val TEXT_SWITCH_MS = 1_500L

/**
 * "Warming up your rewards" / "Loading ad..." dialog shown while a request-on-tap rewarded ad loads (revive CTA).
 * Stateless: [visible] comes from AdsViewModel.rewardedLoading; [onCancel] (system back) drops the pending request.
 * Tapping outside does nothing. The ViewModel hides it as soon as the ad is loaded (the ad is shown right after) or the load fails.
 */
@Composable
internal fun RewardedLoadingDialog(
    visible: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    TrackOverlay(OverlayNames.REWARDED_LOADING)
    val texts = listOf(stringResource(R.string.rewarded_loading_title), stringResource(R.string.lose_loading_ad))
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(TEXT_SWITCH_MS)
            index = (index + 1) % texts.size
        }
    }
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        Column(
            modifier = modifier
                .widthIn(min = 240.dp, max = 320.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(GameColors.Card)
                .padding(horizontal = 28.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(40.dp),
                color = GameColors.Primary,
                strokeWidth = 4.dp,
            )
            Text(
                text = texts[index],
                color = GameColors.Title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FredokaFamily,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
