package com.tm.meow.sudoku.puzzle.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/** Rewarded-ad red (Red button face + Sudoku hint ad badge). */
internal val AdBadgeRed = Color(0xFFF03030)

/**
 * Button-only face / lip colours (vivid: HSV saturation ~90-100%, value kept at or below original). The shared [GameColors] Cta* tokens are
 * left as they were: they are also used for text, dots, borders and selection fills where the lift is not wanted.
 */
private object ButtonColors {
    val OrangeFace = Color(0xFFFF9500)
    val OrangeLip = Color(0xFFC96F00)
    val GreenFace = Color(0xFF3FCB3F)
    val GreenLip = Color(0xFF24962A)
    val TealFace = Color(0xFF00C9B7)
    val TealLip = Color(0xFF009487)
    val BlueFace = Color(0xFF2EA8F5)
    val BlueLip = Color(0xFF1C78BE)
    val PinkFace = Color(0xFFFF4D8D)
    val PinkLip = Color(0xFFD12A67)
    val RedFace = Color(0xFFF03030)
    val RedLip = Color(0xFFB01212)
    val CreamFace = Color(0xFFFFEFD2)
    val CreamLip = Color(0xFFE2D2C0)
}

/** Colour set for a 3D button: [face] on top of a darker [lip]; [content] = text/icon colour. */
enum class ButtonStyle(val face: Color, val lip: Color, val content: Color, val textShadow: Boolean) {
    Primary(ButtonColors.OrangeFace, ButtonColors.OrangeLip, Color.White, true),
    Secondary(ButtonColors.CreamFace, ButtonColors.CreamLip, GameColors.Title, false),
    Locked(GameColors.CtaGreyFace, GameColors.CtaGreyLip, Color.White, true),
    Green(ButtonColors.GreenFace, ButtonColors.GreenLip, Color.White, true),
    Blue(ButtonColors.BlueFace, ButtonColors.BlueLip, Color.White, true),
    Pink(ButtonColors.PinkFace, ButtonColors.PinkLip, Color.White, true),
    Teal(ButtonColors.TealFace, ButtonColors.TealLip, Color.White, true),
    /** Rewarded-ad CTA red (matches the Sudoku hint ad badge). */
    Red(ButtonColors.RedFace, ButtonColors.RedLip, Color.White, true),
}

/** Pure press math, unit-testable. [progress] 0 = rest, 1 = fully pressed. */
object Button3DMath {
    /** Face downward travel in px; at progress 1 the face sits [lipPx] - [restLipPx] lower. */
    fun faceOffset(progress: Float, lipPx: Float, restLipPx: Float = 1.5f): Float =
        progress.coerceIn(0f, 1f) * (lipPx - restLipPx).coerceAtLeast(0f)

    /** Drop-shadow alpha: full at rest, ~30% when pressed. */
    fun shadowAlpha(progress: Float, restAlpha: Float = 0.22f): Float =
        restAlpha * (1f - 0.7f * progress.coerceIn(0f, 1f))
}

private val LipHeight = 6.dp
private val FaceMinHeight = 56.dp

/** Total reserved height of a [Button3D] (face + lip). Use for fixed-height slots. */
val Button3DHeight: Dp = FaceMinHeight + LipHeight

/**
 * Pill button with a darker lip under a lighter face. Pressed: face travels down over the lip,
 * shadow shrinks, face darkens slightly. Layout never shifts (lip space is always reserved).
 * Clickable stays live when [markDisabled] (semantics-only) so callers can show "Coming soon"; [enabled] = false removes the click entirely.
 */
@Composable
fun Button3D(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Primary,
    contentDescription: String? = null,
    markDisabled: Boolean = false,
    horizontalPadding: Dp = 24.dp,
    totalHeight: Dp = Button3DHeight,
    lipHeight: Dp = LipHeight,
    role: Role = Role.Button,
    selected: Boolean? = null,
    enabled: Boolean = true,
    /** Pass a shared source to let a larger touch target (e.g. a whole card) drive this button's pressed state. */
    interactionSource: MutableInteractionSource? = null,
    /** Optional overrides of [style]'s face / lip; Unspecified = use the style colours (all existing callers). */
    faceColor: Color = Color.Unspecified,
    lipColor: Color = Color.Unspecified,
    /** Stable snake_case button id: logs `btn_click` (screen = [LocalUiScreen]). Null = the tap logs its own event elsewhere. */
    analyticsId: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val faceBase = if (faceColor.isSpecified) faceColor else style.face
    val lipBase = if (lipColor.isSpecified) lipColor else style.lip
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val tapClick = rememberTapClick(onClick, analyticsId) // shared UI tap cue: covers PillButton, Home CTAs, outcome dialogs
    val pressed by source.collectIsPressedAsState()
    val progress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessHigh),
        label = "button3dPress",
    )
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = totalHeight)
            .drawBehind {
                val lip = lipHeight.toPx()
                val travel = Button3DMath.faceOffset(progress, lip)
                val faceH = size.height - lip
                val r = CornerRadius(faceH / 2f)
                val faceSize = Size(size.width, faceH)
                // soft shadow: stacked translucent pills under the lip
                val a = Button3DMath.shadowAlpha(progress)
                for (i in 3 downTo 1) {
                    val grow = i * 1.2.dp.toPx()
                    drawRoundRect(
                        Color.Black.copy(alpha = a / (i + 1)),
                        Offset(-grow / 2f, lip + 1.dp.toPx() - grow / 2f),
                        Size(size.width + grow, faceH + grow),
                        CornerRadius(faceH / 2f + grow / 2f),
                    )
                }
                drawRoundRect(lipBase, Offset(0f, lip), faceSize, r)
                val faceTop = Offset(0f, travel)
                val face = androidx.compose.ui.graphics.lerp(faceBase, lipBase, 0.15f * progress)
                drawRoundRect(
                    Brush.verticalGradient(
                        listOf(androidx.compose.ui.graphics.lerp(face, Color.White, 0.18f), face),
                        startY = travel,
                        endY = travel + faceH,
                    ),
                    faceTop, faceSize, r,
                )
                val inset = 1.5.dp.toPx()
                drawRoundRect(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.45f), Color.Transparent),
                        startY = travel,
                        endY = travel + faceH * 0.6f,
                    ),
                    Offset(inset, travel + inset),
                    Size(size.width - 2 * inset, faceH - 2 * inset),
                    CornerRadius((faceH - 2 * inset) / 2f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            .semantics(mergeDescendants = true) {
                if (contentDescription != null) this.contentDescription = contentDescription
                if (markDisabled || !enabled) disabled()
                if (selected != null) this.selected = selected
            }
            // enabled = false: no click at all (no ripple, no press travel, not focusable); markDisabled keeps the click live.
            .then(if (enabled) Modifier.clickable(interactionSource = source, indication = null, role = role, onClick = tapClick) else Modifier)
            .padding(start = horizontalPadding, end = horizontalPadding, bottom = lipHeight)
            .graphicsLayer { translationY = Button3DMath.faceOffset(progress, lipHeight.toPx()) },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = { CtaTextAlign { content() } },
    )
}

/** Every CTA label centers inside its button (multi-line / long translations included). */
@Composable
private fun CtaTextAlign(content: @Composable () -> Unit) {
    ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(textAlign = TextAlign.Center)), content)
}
