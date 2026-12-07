package com.tm.meow.sudoku.puzzle.ui.screens.shop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily

/** Colours of the purple "Forever" (remove ads) Store card. Sampled from the reference screenshot; kept out of GameColors on purpose. */
internal object ForeverCardColors {
    val FaceTop = Color(0xFF8E69D4)
    val FaceBottom = Color(0xFF6F4FBA)
    val Rim = Color(0xFFC99EF7)
    val Lip = Color(0xFF5B37A8)
    val Shadow = Color(0xFF3A1E7A)
    val Gloss = Color(0x59FFFFFF)
    val BadgeFill = Color(0xFFF9B8CC)
    val BadgeText = Color(0xFFD6336C)
    val PriceFill = Color.White
    val PriceText = Color(0xFF5A2D0C)
    val BodyText = Color.White
}

private val CardRadius = 28.dp
private val LipHeight = 6.dp
private val RimWidth = 3.dp

/** Below this width of the text column the "Best Value" pill drops under the title instead of squeezing it. */
private val StackBadgeBelow = 176.dp

/**
 * Purple "Forever" card: title + Best Value pill + blurb on the left, gift art, then price pill over BUY on the right.
 * Stateless. [owned] swaps price + BUY for an Owned pill. [price] null = loading / unavailable placeholder.
 */
@Composable
internal fun ForeverCard(
    offer: AdsOfferUi,
    catalog: CatalogStatus,
    onBuy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val owned = offer.ownership == OfferOwnership.OWNED
    val title = stringResource(R.string.shop_forever_title)
    val shape = RoundedCornerShape(CardRadius)
    Box(
        modifier
            .fillMaxWidth()
            .shadow(8.dp, shape, ambientColor = ForeverCardColors.Shadow, spotColor = ForeverCardColors.Shadow)
            .background(ForeverCardColors.Lip, shape),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(bottom = LipHeight)
                .background(Brush.verticalGradient(listOf(ForeverCardColors.FaceTop, ForeverCardColors.FaceBottom)), shape)
                .drawWithContent {
                    // Soft inner top gloss under the content: white fading out over the top ~45% of the face.
                    drawRect(Brush.verticalGradient(listOf(ForeverCardColors.Gloss, Color.Transparent), endY = size.height * 0.45f))
                    drawContent()
                }
                .border(RimWidth, ForeverCardColors.Rim, shape)
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextBlock(title, Modifier.weight(1f))
                Image(
                    painter = painterResource(R.drawable.store_gift),
                    contentDescription = null,
                    modifier = Modifier.width(60.dp),
                )
                Spacer(Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (owned) {
                        PricePill(stringResource(R.string.shop_owned))
                    } else {
                        PricePill(
                            when {
                                offer.price != null -> offer.price
                                catalog == CatalogStatus.LOADING -> stringResource(R.string.shop_price_loading)
                                else -> stringResource(R.string.shop_price_unavailable)
                            },
                        )
                        Spacer(Modifier.height(6.dp))
                        ShopButton(
                            text = stringResource(R.string.shop_buy),
                            description = buyDescription(title, offer.price),
                            enabled = offer.buyEnabled,
                            style = ButtonStyle.Primary,
                            onClick = onBuy,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextBlock(title: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val stack = maxWidth < StackBadgeBelow
        Column {
            if (stack) {
                ForeverTitle(title)
                Spacer(Modifier.height(4.dp))
                BestValuePill()
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ForeverTitle(title, Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    BestValuePill()
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.shop_forever_card_desc),
                color = ForeverCardColors.BodyText,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontFamily = FredokaFamily,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(shadow = Shadow(Color(0x40000000), Offset(0f, 1.5f), 2f)),
            )
        }
    }
}

@Composable
private fun ForeverTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier,
        color = ForeverCardColors.BodyText,
        fontSize = 28.sp,
        fontFamily = FredokaFamily,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(shadow = Shadow(Color(0x66000000), Offset(0f, 2f), 3f)),
    )
}

@Composable
private fun BestValuePill() {
    Text(
        text = stringResource(R.string.shop_badge_best_value),
        modifier = Modifier
            .background(ForeverCardColors.BadgeFill, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        color = ForeverCardColors.BadgeText,
        fontSize = 12.sp,
        fontFamily = FredokaFamily,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun PricePill(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .background(ForeverCardColors.PriceFill, CircleShape)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        color = ForeverCardColors.PriceText,
        fontSize = 18.sp,
        fontFamily = FredokaFamily,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
    )
}
