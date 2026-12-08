package com.tm.meow.sudoku.puzzle.ui.screens.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.domain.model.MilestoneStatus
import com.tm.meow.sudoku.puzzle.ui.components.Button3D
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.components.HeadingBanner
import com.tm.meow.sudoku.puzzle.ui.components.HeadingImage
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.cappedSp
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.components.LocalNavBarOverlap
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val DOTS_PER_ROW = 10
private val StreakInk = Color(0xFF6B2E0F)
private val TodayRing = Color(0xFFFFC400)
private val RowFill = Color(0xFFFBF3EC)
private val ChipFill = Color(0xFFFDEBE1)
private val CardShape = RoundedCornerShape(24.dp)
private val RowShape = RoundedCornerShape(18.dp)

/** Fixed widths keep the three reward columns aligned across rows, whatever the row's status. */
private val DayLabelWidth = 60.dp
private val TrailingWidth = 80.dp
private val RewardColumns = listOf(Booster.CAT, Booster.HINT, Booster.MOUSE)

/** Disc fill + paw colour of one day state. */
private class PawTone(val fill: Color, val paw: Color)

private val PlayedTone = PawTone(fill = Color(0xFFFFD9E8), paw = Color(0xFFF0508C))
private val WonTone = PawTone(fill = Color(0xFFD8F3D0), paw = Color(0xFF3E9E39))
private val MissedTone = PawTone(fill = Color(0xFFEDE7E2), paw = Color(0xFFC3B8B0))

private fun toneOf(state: DayDotState): PawTone = when (state) {
    DayDotState.DAILY_DONE -> WonTone
    DayDotState.PLAYED -> PlayedTone
    DayDotState.MISSED, DayDotState.FUTURE -> MissedTone
}

/**
 * Full-screen Daily Streak: current + best streak, Mon-Sun week row and the last 30 days
 * (pink = played, green = Daily Challenge won, grey = missed). Stateless: data in, lambda out.
 */
@Composable
fun StreakScreen(
    calendar: StreakCalendarUi?,
    rewards: StreakRewardUi,
    onClaim: (day: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.streak_title)
    val data = calendar ?: EMPTY
    // Nav bar overlaps the bottom of this screen (background runs under it): pad the scroll content so the last row clears it.
    val navBarOverlap = LocalNavBarOverlap.current

    Column(
        modifier
            .fillMaxSize()
            .background(GameColors.ScreenBackground)
            .systemBarsPadding()
            .semantics { paneTitle = title },
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = navBarOverlap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            HeadingImage(HeadingBanner.STREAK, title)
            Spacer(Modifier.height(8.dp))
            IconImage(R.drawable.ic_yarn_ball, size = 120.dp)
            Spacer(Modifier.height(4.dp))
            Text(
                data.current.toString(),
                color = StreakInk,
                fontSize = 72.sp,
                fontFamily = FredokaFamily,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.streak_current_label),
                color = StreakInk,
                fontSize = 24.sp,
                fontFamily = FredokaFamily,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.streak_best_chip, data.best),
                color = StreakInk,
                fontSize = 16.sp,
                fontFamily = FredokaFamily,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .background(ChipFill, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(16.dp))

            if (data.week.isNotEmpty()) {
                StreakCard {
                    Row(Modifier.fillMaxWidth()) {
                        for (day in data.week) WeekCell(day, Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            StreakCard {
                CardTitle(stringResource(R.string.streak_last_30))
                Spacer(Modifier.height(10.dp))
                if (data.recent.isNotEmpty()) {
                    Column(
                        Modifier.widthIn(max = 316.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (row in data.recent.chunked(DOTS_PER_ROW)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (day in row) RecentDot(day, Modifier.weight(1f).aspectRatio(1f))
                                repeat(DOTS_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Legend(PlayedTone.paw, stringResource(R.string.streak_legend_played))
                    Legend(WonTone.paw, stringResource(R.string.streak_legend_daily))
                    Legend(MissedTone.paw, stringResource(R.string.streak_legend_missed))
                }
            }

            if (rewards.visible) {
                Spacer(Modifier.height(12.dp))
                RewardTrack(rewards = rewards, onClaim = onClaim)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** White rounded card shared by the week, history and rewards blocks. */
@Composable
private fun StreakCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .shadow(2.dp, CardShape)
            .background(GameColors.Card, CardShape)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.semantics { heading() },
        color = StreakInk,
        fontSize = 18.sp,
        fontFamily = FredokaFamily,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Milestones of the 30-day cycle, one row each (locked / claimable / claimed). */
@Composable
private fun RewardTrack(rewards: StreakRewardUi, onClaim: (Int) -> Unit) {
    StreakCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CardTitle(stringResource(R.string.streak_rewards_title), Modifier.weight(1f).padding(start = 4.dp, end = 8.dp))
            Row(
                Modifier.background(ChipFill, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconImage(R.drawable.nav_streak, size = 22.dp)
                Text(
                    stringResource(R.string.streak_rewards_progress, rewards.cycleDay, rewards.cycleLength),
                    color = StreakInk,
                    fontSize = cappedSp(14f),
                    fontFamily = FredokaFamily,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in rewards.milestones) MilestoneRow(m, onClaim)
        }
    }
}

@Composable
private fun MilestoneRow(m: MilestoneUi, onClaim: (Int) -> Unit) {
    val labels = m.lines.map { rewardLabel(it) }
    val summary = labels.joinToString(", ")
    val description = when (m.status) {
        MilestoneStatus.LOCKED -> stringResource(R.string.streak_reward_node_locked, m.day, summary)
        MilestoneStatus.CLAIMABLE -> stringResource(R.string.streak_reward_node_claimable, m.day, summary)
        MilestoneStatus.CLAIMED -> stringResource(R.string.streak_reward_node_claimed, m.day, summary)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(RowFill, RowShape)
            .heightIn(min = 48.dp)
            .padding(start = 10.dp, end = 6.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.streak_reward_day, m.day),
                color = StreakInk,
                fontSize = cappedSp(15f),
                fontWeight = FontWeight.Medium,
                fontFamily = FredokaFamily,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.width(DayLabelWidth).clearAndSetSemantics { },
            )
            for (booster in RewardColumns) {
                val line = m.lines.firstOrNull { it.booster == booster }
                Row(
                    Modifier
                        .weight(1f)
                        .alpha(if (m.status == MilestoneStatus.CLAIMED) 0.6f else 1f)
                        .clearAndSetSemantics { },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (line != null) {
                        RewardBoosterIcon(line.booster, size = 20.dp)
                        Text(
                            "×" + line.amount,
                            color = StreakInk,
                            fontSize = cappedSp(14f),
                            fontWeight = FontWeight.Medium,
                            fontFamily = FredokaFamily,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        Box(Modifier.width(TrailingWidth), contentAlignment = Alignment.CenterEnd) {
            when (m.status) {
                MilestoneStatus.CLAIMABLE -> Button3D(
                    onClick = { onClaim(m.day) },
                    style = ButtonStyle.Green,
                    contentDescription = stringResource(R.string.streak_reward_claim_description, m.day, summary),
                    horizontalPadding = 6.dp,
                    totalHeight = 42.dp,
                    lipHeight = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(R.string.streak_reward_claim),
                        color = Color.White,
                        fontSize = cappedSp(16f),
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FredokaFamily,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        style = androidx.compose.ui.text.TextStyle(
                            lineHeight = cappedSp(19f),
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                            ),
                        ),
                    )
                }
                MilestoneStatus.CLAIMED -> IconImage(
                    R.drawable.ic_check,
                    size = 30.dp,
                    tint = WonTone.paw,
                    modifier = Modifier.clearAndSetSemantics { },
                )
                MilestoneStatus.LOCKED -> Box(
                    Modifier
                        .size(30.dp)
                        .shadow(2.dp, CircleShape)
                        .background(GameColors.Card, CircleShape)
                        .clearAndSetSemantics { },
                    contentAlignment = Alignment.Center,
                ) {
                    IconImage(R.drawable.ic_lock, size = 16.dp, tint = GameColors.LockedPill)
                }
            }
        }
    }
}

private val EMPTY = StreakCalendarUi(current = 0, best = 0, week = emptyList(), recent = emptyList(), dailyTotal = 0)

@Composable
private fun dayName(epochDay: Long): String =
    remember(epochDay) {
        LocalDate.ofEpochDay(epochDay).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }

private fun dateText(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))

@Composable
private fun WeekCell(day: DayUi, modifier: Modifier = Modifier) {
    val name = dayName(day.epochDay)
    val description = when {
        day.isToday -> stringResource(R.string.streak_week_day_today, name)
        day.state == DayDotState.DAILY_DONE || day.state == DayDotState.PLAYED ->
            stringResource(R.string.streak_week_day_played, name)
        else -> stringResource(R.string.streak_week_day_missed, name)
    }
    Column(
        modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            name,
            color = StreakInk,
            fontSize = cappedSp(13f),
            fontFamily = FredokaFamily,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Spacer(Modifier.height(4.dp))
        PawDisc(day, Modifier.padding(horizontal = 2.dp).widthIn(max = 40.dp).fillMaxWidth().aspectRatio(1f))
    }
}

/** Round day marker: paw tinted by state, yellow ring on today. The caller sizes it. */
@Composable
private fun PawDisc(day: DayUi, modifier: Modifier = Modifier) {
    val tone = toneOf(day.state)
    Box(
        modifier
            .background(tone.fill, CircleShape)
            .then(if (day.isToday) Modifier.border(2.5.dp, TodayRing, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_paw),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(0.6f),
            colorFilter = ColorFilter.tint(tone.paw),
        )
    }
}

@Composable
private fun RecentDot(day: DayUi, modifier: Modifier = Modifier) {
    val description = when (day.state) {
        DayDotState.DAILY_DONE -> stringResource(R.string.streak_dot_daily, dateText(day.epochDay))
        DayDotState.PLAYED -> stringResource(R.string.streak_dot_played, dateText(day.epochDay))
        else -> stringResource(R.string.streak_dot_missed, dateText(day.epochDay))
    }
    PawDisc(day, modifier.semantics { contentDescription = description })
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Text(label, color = StreakInk, fontSize = 13.sp, fontFamily = FredokaFamily)
    }
}
