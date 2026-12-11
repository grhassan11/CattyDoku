package com.tm.meow.sudoku.puzzle.ui.screens.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.model.PlayerProfile
import com.tm.meow.sudoku.puzzle.ui.components.rememberTapClick
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/**
 * Plain flat pill: white face, 1dp cream border, soft 2dp shadow, 34dp avatar with a thin 1dp ring and a SemiBold 14sp name
 * (ellipsis). Pill is about 42dp tall inside the 56dp Home top row; the outer box is >= 48dp for the touch target. Stateless: state +
 * lambda. Caller limits the width (modifier) so it never runs into the Remove ads badge.
 */
@Composable
fun ProfileChip(
    profile: PlayerProfile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.profile_open_description, profile.username)
    // One clickable on the 48dp outer box (touch target, no indication); the ripple is drawn on the visible pill via the shared source.
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = rememberTapClick(onClick, "profile_chip")),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .shadow(2.dp, CircleShape)
                .background(GameColors.Card, CircleShape)
                .border(1.dp, GameColors.CtaCreamLip, CircleShape)
                .clip(CircleShape) // after shadow / background so the shadow is kept; bounds the ripple to the pill
                .indication(source, ripple())
                .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(avatarRes(profile.avatarId)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(1.dp, GameColors.CtaCreamLip, CircleShape),
            )
            Text(
                profile.username,
                color = GameColors.Title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FredokaFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).clearAndSetSemantics { },
            )
        }
    }
}
