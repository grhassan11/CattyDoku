package com.tm.meow.sudoku.puzzle.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.screens.game.rememberAnimationsEnabled
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/** Chunky dialog tokens, shared so rows/buttons inside dialog content can match the card. */
object ChunkyDialogTokens {
    val CornerRadius = 28.dp
    val BorderWidth = 3.dp
    val LedgeHeight = 6.dp
    val Border: Color = GameColors.Title
    val Ledge: Color = lerp(GameColors.Title, Color.Black, 0.35f)
    val Surface: Color = GameColors.StatCardBg
    val HeaderFill: Color = GameColors.CtaCreamFace
    val HeaderDivider: Color = GameColors.CtaCreamLip
    /** Title + close X. */
    val TitleColor: Color = GameColors.Title
    /** Inner rows: cream fill, cream-lip outline. */
    val RowFill: Color = GameColors.CtaCreamFace
    val RowBorder: Color = GameColors.CtaCreamLip
}

/** Blue dialog palette (tutorial dialogs, App Language). Pass into [ChunkyDialog] color params. */
object ChunkyDialogBlue {
    val Border: Color = Color(0xFF1C78BE) // == ButtonStyle.Blue.lip
    val Ledge: Color = Color(0xFF124E7B)
    val Header: Color = Color(0xFFBFE2F7)
    val HeaderDivider: Color = Color(0xFF8CC4E6)
    val Surface: Color = Color(0xFFEAF6FD)
    val DarkBlue: Color = Color(0xFF124E7B) // title + close X
    val Black: Color = Color(0xFF000000)
}

/** Light-purple dialog palette (Rate Us). Pass into [ChunkyDialog] color params. */
object ChunkyDialogPurple {
    val Border: Color = Color(0xFF9B7CCB)
    val Ledge: Color = Color(0xFF7656A8)
    val Header: Color = Color(0xFFD9C7F2)
    val HeaderDivider: Color = Color(0xFFC3A8E6)
    val Surface: Color = Color(0xFFF5EFFD)
    val DarkPurple: Color = Color(0xFF3E2A63) // title + close X + body text
}

/**
 * Chunky game-style modal: scrim + pop-in card (thick maroon border, hard offset ledge, cream header with
 * bold title + close X, scrollable-friendly [content], optional [actions] row of Button3D/PillButton).
 *
 * - back / scrim tap / X all call [onDismiss].
 * - [content] is a ColumnScope: give scrolling content `Modifier.weight(1f, fill = false)` so a tall list scrolls
 *   inside the card (card is capped at [maxHeight]).
 * - [actions] sits under the content with generous padding; pass e.g. a full-width `PillButton`.
 */
@Composable
fun ChunkyDialog(
    title: String,
    onDismiss: () -> Unit,
    closeDescription: String,
    modifier: Modifier = Modifier,
    maxWidth: androidx.compose.ui.unit.Dp = 380.dp,
    maxHeight: androidx.compose.ui.unit.Dp = 600.dp,
    borderColor: Color = ChunkyDialogTokens.Border,
    ledgeColor: Color = ChunkyDialogTokens.Ledge,
    headerColor: Color = ChunkyDialogTokens.HeaderFill,
    headerDividerColor: Color = ChunkyDialogTokens.HeaderDivider,
    surfaceColor: Color = ChunkyDialogTokens.Surface,
    titleColor: Color = ChunkyDialogTokens.TitleColor,
    closeIconColor: Color = titleColor,
    titleWeight: FontWeight = FontWeight.Bold,
    titleFontSize: TextUnit? = null,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
    /** Stable analytics name (see [OverlayNames]): logs `screen_view` on show, `btn_click` for close X / scrim, and scopes inner `btn_click`s. Null = untracked. */
    analyticsName: String? = null,
    /** false when dismissing already logs its own event (e.g. `rate_prompt` dismissed): no extra close / scrim `btn_click`. */
    analyticsLogDismiss: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (analyticsName != null) TrackOverlay(analyticsName)
    val uiScreen = analyticsName ?: LocalUiScreen.current
    val logDismiss = analyticsName != null && analyticsLogDismiss
    val closeClick = rememberLoggedClick(onDismiss, if (logDismiss) "close" else null, uiScreen)
    val scrimClick = rememberLoggedClick(onDismiss, if (logDismiss) "scrim_dismiss" else null, uiScreen)
    BackHandler(onBack = onDismiss)
    val shape = RoundedCornerShape(ChunkyDialogTokens.CornerRadius)
    val animate = rememberAnimationsEnabled(null)
    val pop = remember { Animatable(if (animate) 0.88f else 1f) }
    LaunchedEffect(Unit) {
        if (pop.value != 1f) {
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }

    AboveChrome {
        CompositionLocalProvider(LocalUiScreen provides uiScreen) {
        DialogScrim(Modifier.semantics { paneTitle = title }, onClick = scrimClick) {
            val absorb = remember { MutableInteractionSource() }
            Box(
                modifier
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }
                    .padding(bottom = ChunkyDialogTokens.LedgeHeight)
                    .drawBehind {
                        // Hard offset ledge: same rounded rect, shifted down.
                        drawRoundRect(
                            color = ledgeColor,
                            topLeft = Offset(0f, ChunkyDialogTokens.LedgeHeight.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(ChunkyDialogTokens.CornerRadius.toPx()),
                        )
                    },
            ) {
                Column(
                    Modifier
                        .clip(shape)
                        .background(surfaceColor)
                        .border(ChunkyDialogTokens.BorderWidth, borderColor, shape)
                        // Taps inside the card must not reach the scrim (which dismisses).
                        .clickable(interactionSource = absorb, indication = null, onClick = {}),
                ) {
                    Box(
                        Modifier.fillMaxWidth().background(headerColor).height(64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = title,
                            modifier = Modifier.padding(horizontal = 56.dp).semantics { heading() },
                            color = titleColor,
                            fontFamily = FredokaFamily,
                            fontSize = titleFontSize ?: (if (title.length > 13) 22.sp else 28.sp), // explicit size = uniform; default: longer translations stay on one line
                            fontWeight = titleWeight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            Modifier
                                .align(Alignment.CenterEnd)
                                .size(56.dp)
                                .semantics { contentDescription = closeDescription }
                                .clickable(role = Role.Button, onClick = closeClick),
                            contentAlignment = Alignment.Center,
                        ) {
                            IconImage(R.drawable.ic_close, size = 22.dp, tint = closeIconColor)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(3.dp).background(headerDividerColor))
                    content()
                    if (actions != null) {
                        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
                            actions()
                        }
                    }
                }
            }
        }
        }
    }
}
