package com.tm.meow.sudoku.puzzle.ui.screens.rate

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.components.ChunkyDialog
import com.tm.meow.sudoku.puzzle.ui.components.ChunkyDialogPurple
import com.tm.meow.sudoku.puzzle.ui.components.OverlayNames

/**
 * Own "Rate us" dialog on [ChunkyDialog] (light-purple palette): [RateUsContent] under a header with title + close X.
 * Fully stateless: tapping a star IS the action ([onStarSelected]); 4-5 -> store listing, 1-3 -> feedback email,
 * routing in the ViewModel, intents in the host. Back / scrim / X all call [onClose].
 */
@Composable
internal fun RateUsDialog(
    onStarSelected: (stars: Int) -> Unit,
    onClose: () -> Unit,
) {
    ChunkyDialog(
        title = stringResource(R.string.rate_title),
        onDismiss = onClose,
        closeDescription = stringResource(R.string.reward_dialog_close),
        maxWidth = 340.dp,
        titleWeight = FontWeight.SemiBold,
        titleFontSize = 24.sp,
        borderColor = ChunkyDialogPurple.Border,
        ledgeColor = ChunkyDialogPurple.Ledge,
        headerColor = ChunkyDialogPurple.Header,
        headerDividerColor = ChunkyDialogPurple.HeaderDivider,
        surfaceColor = ChunkyDialogPurple.Surface,
        titleColor = ChunkyDialogPurple.DarkPurple,
        closeIconColor = ChunkyDialogPurple.DarkPurple,
        analyticsName = OverlayNames.RATE_DIALOG,
        analyticsLogDismiss = false, // rate_prompt "dismissed" already logs close / back / scrim
    ) {
        RateUsContent(
            onStarSelected = onStarSelected,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            showTitle = false,
            titleColor = ChunkyDialogPurple.DarkPurple,
            bodyColor = ChunkyDialogPurple.DarkPurple,
        )
    }
}
