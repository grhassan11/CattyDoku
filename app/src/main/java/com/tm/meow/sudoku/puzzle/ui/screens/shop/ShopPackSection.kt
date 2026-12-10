package com.tm.meow.sudoku.puzzle.ui.screens.shop

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.tm.meow.sudoku.puzzle.ui.preload.cachedPainterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.components.CatIcon
import com.tm.meow.sudoku.puzzle.ui.components.HintBulb
import com.tm.meow.sudoku.puzzle.ui.components.MouseIcon
import com.tm.meow.sudoku.puzzle.ui.components.rememberTapClick
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.cappedSp
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

private val PanelShape = RoundedCornerShape(24.dp)
private val PackCardShape = RoundedCornerShape(18.dp)
private val RibbonShape = RoundedCornerShape(topStart = 16.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 6.dp)
private val PriceFill = Color(0xFFE3F5DA)

/** Banner art is exported on a 4:3 canvas; replacement art must keep the same ratio. */
private const val BANNER_RATIO = 4f / 3f

/** The single-item art of the 5 packs is drawn smaller than the grouped art of the bigger packs. */
private const val SMALL_PACK_ART_SCALE = 0.72f

/** Per-booster copy, colours and art of one pack section. */
private class PackStyle(
    @param:StringRes val title: Int,
    @param:StringRes val subtitle: Int,
    @param:StringRes val packLabel: Int,
    val panel: Color,
    val top: Color,
    val bottom: Color,
    val ink: Color,
)

private val CatStyle = PackStyle(
    R.string.shop_cats_title, R.string.shop_cats_subtitle, R.string.shop_pack_cats,
    panel = Color(0xFFFFE1EC), top = Color(0xFFFF5F97), bottom = Color(0xFFD81B66),
    ink = Color(0xFFA3104A),
)
private val HintStyle = PackStyle(
    R.string.shop_hints_title, R.string.shop_hints_subtitle, R.string.shop_pack_hints,
    panel = Color(0xFFEFE2FF), top = Color(0xFFA463EC), bottom = Color(0xFF6B2CC2),
    ink = Color(0xFF3F1C80),
)
private val MouseStyle = PackStyle(
    R.string.shop_mice_title, R.string.shop_mice_subtitle, R.string.shop_pack_mice,
    panel = Color(0xFFDFF0FF), top = Color(0xFF45B0F8), bottom = Color(0xFF1368CC),
    ink = Color(0xFF0D3F80),
)

private fun styleOf(booster: Booster): PackStyle = when (booster) {
    Booster.CAT -> CatStyle
    Booster.HINT -> HintStyle
    Booster.MOUSE -> MouseStyle
}

@DrawableRes
private fun packArt(booster: Booster, amount: Int): Int = when (booster) {
    Booster.CAT -> when {
        amount <= 5 -> R.drawable.shop_cat_5
        amount <= 20 -> R.drawable.shop_cat_20
        else -> R.drawable.shop_cat_50
    }
    Booster.HINT -> when {
        amount <= 5 -> R.drawable.shop_hint_5
        amount <= 20 -> R.drawable.shop_hint_20
        else -> R.drawable.shop_hint_50
    }
    Booster.MOUSE -> when {
        amount <= 5 -> R.drawable.shop_mouse_5
        amount <= 20 -> R.drawable.shop_mouse_20
        else -> R.drawable.shop_mouse_50
    }
}

/** Tinted panel: title ribbon + owned balance, subtitle, then the packs side by side as equal-height cards. */
@Composable
internal fun PackSection(
    section: PackSectionUi,
    catalog: CatalogStatus,
    onBuy: (productId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = styleOf(section.booster)
    Column(modifier.fillMaxWidth().clip(PanelShape).background(style.panel).padding(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Ribbon(style) }
            Spacer(Modifier.width(8.dp))
            BalanceChip(section.booster, section.balance)
        }
        Text(
            text = stringResource(style.subtitle),
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 8.dp),
            color = style.ink,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontFamily = FredokaFamily, fontWeight = FontWeight.Medium,
        )
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            section.packs.forEach { pack ->
                PackCard(
                    pack = pack,
                    booster = section.booster,
                    style = style,
                    catalog = catalog,
                    onBuy = { onBuy(pack.productId) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun Ribbon(style: PackStyle) {
    Row(
        Modifier
            .shadow(3.dp, RibbonShape)
            .background(Brush.verticalGradient(listOf(style.top, style.bottom)), RibbonShape)
            .defaultMinSize(minHeight = 40.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(style.title),
            modifier = Modifier.semantics { heading() },
            color = Color.White,
            fontSize = cappedSp(20f),
            fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One pack: art banner flush with the card's top and sides, label, price, BUY. The whole card buys; it shares its
 * interaction source with the button so pressing anywhere on the card shows the button pressed.
 */
@Composable
private fun PackCard(
    pack: PackUi,
    booster: Booster,
    style: PackStyle,
    catalog: CatalogStatus,
    onBuy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(style.packLabel, pack.amount)
    val buy = buyDescription(label, pack.price)
    val source = remember { MutableInteractionSource() }
    val tap = rememberTapClick(onBuy)
    Column(
        modifier
            .shadow(2.dp, PackCardShape)
            .clip(PackCardShape)
            .background(GameColors.Card)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = pack.buyEnabled,
                role = Role.Button,
                onClick = tap,
            )
            .semantics { contentDescription = buy },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PackBanner(
            art = packArt(booster, pack.amount),
            artScale = if (pack.amount <= 5) SMALL_PACK_ART_SCALE else 1f,
            style = style,
        )
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            color = GameColors.Title,
            fontSize = cappedSp(16f),
            lineHeight = cappedSp(19f),
            fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(CircleShape).background(PriceFill)
                .padding(horizontal = 2.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Long localized prices (e.g. "PKR 1,693.50") step down a size instead of clipping.
            PriceText(
                price = pack.price,
                catalog = catalog,
                color = GameColors.CtaGreenLip,
                fontSize = cappedSp(if ((pack.price?.length ?: 0) > 10) 11f else 14f),
            )
        }
        Spacer(Modifier.height(6.dp))
        ShopButton(
            text = stringResource(R.string.shop_buy),
            description = buy,
            enabled = pack.buyEnabled,
            style = ButtonStyle.Green,
            onClick = onBuy,
            // The card already announces the purchase: keep the button out of the accessibility tree.
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).clearAndSetSemantics {},
            horizontalPadding = 4.dp,
            interactionSource = source,
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** Gradient banner with a soft glow behind the art. */
@Composable
private fun PackBanner(
    @DrawableRes art: Int,
    artScale: Float,
    style: PackStyle,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(BANNER_RATIO)
            .background(Brush.verticalGradient(listOf(style.top, style.bottom)))
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                        center = center,
                        radius = size.width * 0.55f,
                    ),
                )
            },
    ) {
        Image(
            painter = cachedPainterResource(art),
            contentDescription = null,
            modifier = Modifier.align(Alignment.Center).fillMaxSize(artScale),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun BalanceChip(booster: Booster, balance: Int) {
    val description = stringResource(R.string.shop_balance_description, balance)
    Surface(
        shape = CircleShape,
        color = GameColors.Card,
        shadowElevation = 1.dp,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Row(
            Modifier.defaultMinSize(minHeight = 40.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (booster) {
                Booster.CAT -> CatIcon(size = 24.dp)
                Booster.HINT -> HintBulb(size = 24.dp)
                Booster.MOUSE -> MouseIcon(size = 24.dp)
            }
            Spacer(Modifier.width(8.dp))
            Text(text = balance.toString(), color = GameColors.Title, fontSize = 18.sp, fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold)
        }
    }
}
