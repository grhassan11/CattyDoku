package com.tm.meow.sudoku.puzzle.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.screens.home.DailyUi
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

private val GreyFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * Compact Daily Challenge card (wraps its content; the caller centres it and caps its width) shown above the bottom nav bar while Home is selected. Same three states the old Daily tab had:
 * Available = full colour + chevron, Locked = dimmed + desaturated + "Unlocks at Level N", Done = dimmed + "Done Today". The tap stays live
 * in every state ([onClick] comes from [rememberDailyTap], which shows the locked / done snackbar); TalkBack reads locked and done as disabled.
 * Stateless: state + lambda only.
 */
@Composable
fun DailyChallengeCard(
    daily: DailyUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.home_daily_challenge)
    val description = when (daily) {
        is DailyUi.Locked -> stringResource(R.string.home_daily_locked_description, daily.requiredLevel)
        DailyUi.Done -> stringResource(R.string.home_daily_done_description)
        DailyUi.Available -> title
    }
    val subtitle = when (daily) {
        is DailyUi.Locked -> stringResource(R.string.home_daily_locked_hint, daily.requiredLevel)
        DailyUi.Done -> stringResource(R.string.home_daily_done)
        DailyUi.Available -> null
    }
    val alpha = if (daily == DailyUi.Available) 1f else 0.6f
    val shape = RoundedCornerShape(22.dp)
    val tapClick = rememberTapClick(onClick, "daily_challenge_card")
    val source = remember { MutableInteractionSource() }
    val press = rememberPressScale(source)
    Row(
        modifier
            .graphicsLayer { scaleX = press; scaleY = press }
            .shadow(3.dp, shape)
            .clip(shape)
            .background(GameColors.Card, shape)
            .border(1.5.dp, GameColors.Coral.copy(alpha = if (daily == DailyUi.Available) 0.7f else 0.25f), shape)
            .defaultMinSize(minHeight = 56.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (daily != DailyUi.Available) disabled()
            }
            .clickable(interactionSource = source, indication = ripple(), role = Role.Button, onClick = tapClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(R.drawable.nav_daily_trophy),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            alpha = alpha,
            colorFilter = if (daily is DailyUi.Locked) GreyFilter else null,
            modifier = Modifier.size(40.dp),
        )
        Column(Modifier.weight(1f, fill = false).clearAndSetSemantics { }) {
            Text(
                title,
                color = GameColors.Wordmark.copy(alpha = alpha),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FredokaFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = GameColors.Body.copy(alpha = alpha),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FredokaFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (daily == DailyUi.Available) {
            // ic_back mirrored = forward chevron (same trick as the jump pill).
            IconImage(
                R.drawable.ic_back,
                size = 18.dp,
                tint = GameColors.Coral,
                modifier = Modifier.graphicsLayer { scaleX = -1f }.clearAndSetSemantics { },
            )
        }
    }
}
