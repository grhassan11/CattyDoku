package com.tm.meow.sudoku.puzzle.ui.screens.shop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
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
import com.tm.meow.sudoku.puzzle.ui.components.Button3D
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.cappedSp
import com.tm.meow.sudoku.puzzle.ui.components.CatIcon
import com.tm.meow.sudoku.puzzle.ui.components.contentMaxWidth
import com.tm.meow.sudoku.puzzle.ui.components.HintBulb
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.MouseIcon
import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import com.tm.meow.sudoku.puzzle.ui.components.LocalNavBarOverlap
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

private val CardShape = RoundedCornerShape(20.dp)
private val BadgeShape = RoundedCornerShape(8.dp)

/**
 * LazyColumn item index of each section. [hasTopItem] = the leading "ads" item exists (Remove Ads card and/or the
 * unavailable notice); without it the packs shift up by one. An index past the end is clamped by LazyColumn, so a
 * stale deep-link section can never crash.
 */
private fun sectionIndex(section: Booster?, hasTopItem: Boolean): Int {
    val first = if (hasTopItem) 1 else 0
    return when (section) {
        Booster.CAT -> first
        Booster.HINT -> first + 1
        Booster.MOUSE -> first + 2
        null -> 0
    }
}

/**
 * The Shop. Stateless: state + lambdas only. Prices are exactly the strings in [ShopUiState] (Play's localized
 * formattedPrice); a missing price shows a loading dash and its buy button is disabled.
 */
@Composable
fun ShopScreen(
    state: ShopUiState,
    snackbarHostState: SnackbarHostState,
    initialSection: Booster?,
    showBack: Boolean,
    onBack: () -> Unit,
    onRestore: () -> Unit,
    onBuy: (productId: String) -> Unit,
    onManageSubscription: () -> Unit,
    onPrivacy: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasTopItem = state.showRemoveAds || state.catalog == CatalogStatus.UNAVAILABLE
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = sectionIndex(initialSection, hasTopItem))
    // Nav bar overlaps the bottom of this screen (background runs under it): pad the list so the footer clears it.
    val navBarOverlap = LocalNavBarOverlap.current
    Box(modifier.fillMaxSize().background(GameColors.ScreenBackground)) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            ShopTopBar(restoreEnabled = !state.busy, showBack = showBack, onBack = onBack, onRestore = onRestore)
            if (state.restoring) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    color = GameColors.CtaGreenLip,
                    trackColor = GameColors.RuleCard,
                )
            }
            // Centered, width-capped column on tablets / foldables.
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxHeight().contentMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp + navBarOverlap),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (hasTopItem) {
                    item(key = "ads") {
                        Column {
                            if (state.catalog == CatalogStatus.UNAVAILABLE) {
                                UnavailableNotice(onRetry)
                                if (state.showRemoveAds) Spacer(Modifier.height(16.dp))
                            }
                            if (state.showRemoveAds) RemoveAdsCard(state, onBuy, onManageSubscription)
                        }
                    }
                }
                for (section in state.sections) {
                    item(key = "section_${section.booster.name}") {
                        PackSection(section, state.catalog, onBuy)
                    }
                }
                item(key = "footer") {
                    ShopFooter(restoreEnabled = !state.busy, onRestore = onRestore, onPrivacy = onPrivacy)
                }
            }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .systemBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        )
    }
}

// ------------------------------------------------------------------ top bar / footer

/** [showBack] false on the persistent-nav tab (Store tab); true on the Store detour opened from a booster dialog (no nav bar there). */
@Composable
private fun ShopTopBar(restoreEnabled: Boolean, showBack: Boolean, onBack: () -> Unit, onRestore: () -> Unit) {
    val backDescription = stringResource(R.string.shop_back)
    val title = stringResource(R.string.shop_title)
    Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp)) {
        if (showBack) {
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
                    .semantics { contentDescription = backDescription },
                shape = CircleShape,
                color = GameColors.Card,
                shadowElevation = 2.dp,
                onClick = onBack,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    IconImage(R.drawable.ic_back, size = 24.dp, tint = GameColors.Body)
                }
            }
        }
        Text(
            text = title,
            modifier = Modifier.align(Alignment.Center).semantics { heading() },
            color = GameColors.Title,
            fontSize = 24.sp,
            fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold,
        )
        if (SHOW_RESTORE) {
            TextButton(
                onClick = onRestore,
                enabled = restoreEnabled,
                modifier = Modifier.align(Alignment.CenterEnd).heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.shop_restore),
                    color = if (restoreEnabled) GameColors.CtaGreenLip else GameColors.Disabled,
                    fontSize = 16.sp,
                    fontFamily = FredokaFamily, fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** Set true to show the Restore controls (top bar + footer). Rendering only; restore logic untouched. */
private const val SHOW_RESTORE = false

@Composable
private fun ShopFooter(restoreEnabled: Boolean, onRestore: () -> Unit, onPrivacy: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (SHOW_RESTORE) {
            FooterLink(stringResource(R.string.shop_footer_restore), onRestore, enabled = restoreEnabled)
            FooterDot()
        }
        FooterLink(stringResource(R.string.shop_footer_privacy), onPrivacy)
    }
}

@Composable
private fun FooterLink(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        Text(text = text, color = GameColors.Body, fontSize = 14.sp, fontFamily = FredokaFamily, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FooterDot() {
    Text(text = "·", color = GameColors.Body, fontSize = 14.sp)
}

@Composable
private fun UnavailableNotice(onRetry: () -> Unit) {
    Surface(shape = CardShape, color = GameColors.RuleCard) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.shop_unavailable),
                modifier = Modifier.weight(1f),
                color = GameColors.Title,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(
                    text = stringResource(R.string.shop_try_again),
                    color = GameColors.CtaGreenLip,
                    fontFamily = FredokaFamily, fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ remove ads

/** Set true to offer "Remove Ads Forever" for purchase. Rendering only; billing/entitlement logic untouched. */
private const val SHOW_FOREVER_OFFER = true

/** Set true to re-offer the Monthly subscription for purchase. Rendering only; billing/entitlement logic untouched. */
private const val SHOW_MONTHLY_OFFER = false

@Composable
private fun RemoveAdsCard(state: ShopUiState, onBuy: (String) -> Unit, onManage: () -> Unit) {
    // Existing monthly subscribers always keep their row (Active chip + Manage), even while the offer is hidden.
    val showMonthly = SHOW_MONTHLY_OFFER || state.monthly.ownership == OfferOwnership.ACTIVE || state.monthly.canManage
    // Forever: purchase offer gated by flag; existing owners still see their Owned row.
    val showForever = SHOW_FOREVER_OFFER || state.forever.ownership == OfferOwnership.OWNED
    Column {
        SectionLabel(stringResource(R.string.shop_remove_ads_header).uppercase())
        Spacer(Modifier.height(8.dp))
        Surface(shape = CardShape, color = GameColors.Card, shadowElevation = 1.dp) {
            Column {
                if (showMonthly) MonthlyRow(state.monthly, state.catalog, onBuy, onManage)
                if (showMonthly && showForever) HorizontalDivider(color = GameColors.RuleCard)
                if (showForever) ForeverRow(state.forever, state.catalog, onBuy)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.shop_rewarded_caption),
            modifier = Modifier.fillMaxWidth(),
            color = GameColors.Body,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MonthlyRow(offer: AdsOfferUi, catalog: CatalogStatus, onBuy: (String) -> Unit, onManage: () -> Unit) {
    val title = stringResource(R.string.shop_monthly_title)
    val priceText = offer.price?.let { stringResource(R.string.shop_monthly_price, it) }
    OfferRow(
        title = title,
        description = stringResource(R.string.shop_monthly_desc),
        badge = PackBadge.NONE,
        price = priceText,
        catalog = catalog,
        priceColor = GameColors.CtaGreenLip,
        showPrice = !offer.canManage && offer.ownership != OfferOwnership.ACTIVE,
    ) {
        when {
            offer.ownership == OfferOwnership.ACTIVE || offer.canManage -> {
                val manageDescription = stringResource(R.string.shop_manage_description)
                StateChip(stringResource(R.string.shop_active))
                Spacer(Modifier.width(8.dp))
                ShopButton(
                    text = stringResource(R.string.shop_manage),
                    description = manageDescription,
                    enabled = true,
                    style = ButtonStyle.Secondary,
                    onClick = onManage,
                )
            }
            else -> ShopButton(
                text = stringResource(R.string.shop_buy),
                description = buyDescription(title, priceText),
                enabled = offer.buyEnabled,
                style = ButtonStyle.Green,
                onClick = { onBuy(offer.productId) },
            )
        }
    }
}

@Composable
private fun ForeverRow(offer: AdsOfferUi, catalog: CatalogStatus, onBuy: (String) -> Unit) {
    val title = stringResource(R.string.shop_forever_title)
    OfferRow(
        title = title,
        description = stringResource(R.string.shop_forever_desc),
        badge = PackBadge.BEST_VALUE,
        price = offer.price,
        catalog = catalog,
        priceColor = GameColors.Coral,
        showPrice = offer.ownership != OfferOwnership.OWNED,
    ) {
        if (offer.ownership == OfferOwnership.OWNED) {
            StateChip(stringResource(R.string.shop_owned))
        } else {
            ShopButton(
                text = stringResource(R.string.shop_buy),
                description = buyDescription(title, offer.price),
                enabled = offer.buyEnabled,
                style = ButtonStyle.Primary,
                onClick = { onBuy(offer.productId) },
            )
        }
    }
}

@Composable
private fun OfferRow(
    title: String,
    description: String,
    badge: PackBadge,
    price: String?,
    catalog: CatalogStatus,
    priceColor: Color,
    showPrice: Boolean,
    action: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Leading block takes whatever the fixed-size trailing group leaves; text wraps at word boundaries only.
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Badge is measured first (non-weighted) so it is never squeezed; title shrinks/ellipsizes instead.
                if (badge != PackBadge.NONE) {
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f, fill = false),
                        color = GameColors.Title,
                        fontSize = 20.sp,
                        fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Badge(badge)
                } else {
                    Text(
                        text = title,
                        color = GameColors.Title,
                        fontSize = 20.sp,
                        fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(text = description, color = GameColors.Body, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        // Trailing group: price stacked over the action, right-aligned, never wraps.
        Column(horizontalAlignment = Alignment.End) {
            if (showPrice) {
                PriceText(price, catalog, priceColor)
                Spacer(Modifier.height(6.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) { action() }
        }
    }
}

// ------------------------------------------------------------------ packs

@Composable
private fun PackSection(section: PackSectionUi, catalog: CatalogStatus, onBuy: (String) -> Unit) {
    val copy = sectionCopy(section.booster)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel(stringResource(copy.title).uppercase())
                Text(
                    text = stringResource(copy.subtitle),
                    color = GameColors.Body,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            BalanceChip(section.booster, section.balance)
        }
        Spacer(Modifier.height(8.dp))
        Surface(shape = CardShape, color = GameColors.Card, shadowElevation = 1.dp) {
            Column {
                section.packs.forEachIndexed { index, pack ->
                    if (index > 0) HorizontalDivider(color = GameColors.RuleCard)
                    PackRow(pack, copy.packLabel, catalog, onBuy)
                }
            }
        }
    }
}

@Composable
private fun PackRow(pack: PackUi, labelRes: Int, catalog: CatalogStatus, onBuy: (String) -> Unit) {
    val label = stringResource(labelRes, pack.amount)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Title block shrinks first; badge sits under the title (single-line) so it never competes with price/Buy.
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = GameColors.Title,
                fontSize = 20.sp,
                fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (pack.badge != PackBadge.NONE) {
                Spacer(Modifier.height(2.dp))
                Badge(pack.badge)
            }
        }
        Spacer(Modifier.width(8.dp))
        PriceText(
            price = pack.price,
            catalog = catalog,
            color = if (pack.badge == PackBadge.BEST_VALUE) GameColors.Coral else GameColors.CtaGreenLip,
        )
        Spacer(Modifier.width(10.dp))
        ShopButton(
            text = stringResource(R.string.shop_buy),
            description = buyDescription(label, pack.price),
            enabled = pack.buyEnabled,
            style = ButtonStyle.Green,
            onClick = { onBuy(pack.productId) },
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

private class SectionCopy(val title: Int, val subtitle: Int, val packLabel: Int)

private fun sectionCopy(booster: Booster): SectionCopy = when (booster) {
    Booster.CAT -> SectionCopy(R.string.shop_cats_title, R.string.shop_cats_subtitle, R.string.shop_pack_cats)
    Booster.HINT -> SectionCopy(R.string.shop_hints_title, R.string.shop_hints_subtitle, R.string.shop_pack_hints)
    Booster.MOUSE -> SectionCopy(R.string.shop_mice_title, R.string.shop_mice_subtitle, R.string.shop_pack_mice)
}

// ------------------------------------------------------------------ small parts

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.semantics { heading() },
        color = GameColors.Body,
        fontSize = 14.sp,
        fontFamily = FredokaFamily, fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp,
    )
}

@Composable
private fun Badge(badge: PackBadge) {
    val (textRes, color) = when (badge) {
        PackBadge.BEST_VALUE -> R.string.shop_badge_best_value to GameColors.Coral
        PackBadge.POPULAR -> R.string.shop_badge_popular to GameColors.CtaGreenLip
        PackBadge.NONE -> return
    }
    Text(
        text = stringResource(textRes),
        modifier = Modifier
            .clip(BadgeShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        color = color,
        fontSize = 11.sp,
        fontFamily = FredokaFamily, fontWeight = FontWeight.Medium,
        letterSpacing = 0.5.sp,
        maxLines = 1,
        softWrap = false,
    )
}

/** Localized Play price, or a placeholder while loading / when unavailable. */
@Composable
private fun PriceText(price: String?, catalog: CatalogStatus, color: Color) {
    val text = when {
        price != null -> price
        catalog == CatalogStatus.LOADING -> stringResource(R.string.shop_price_loading)
        else -> stringResource(R.string.shop_price_unavailable)
    }
    Text(
        text = text,
        color = if (price != null) color else GameColors.Body,
        fontSize = 16.sp,
        fontFamily = FredokaFamily, fontWeight = FontWeight.Medium,
        textAlign = TextAlign.End,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun StateChip(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .clip(CircleShape)
            .background(GameColors.ToggleOn.copy(alpha = 0.22f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        color = GameColors.CtaGreenLip,
        fontSize = 15.sp,
        fontFamily = FredokaFamily, fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun buyDescription(item: String, price: String?): String =
    if (price != null) stringResource(R.string.shop_buy_description, item, price) else item

@Composable
private fun ShopButton(
    text: String,
    description: String,
    enabled: Boolean,
    style: ButtonStyle,
    onClick: () -> Unit,
) {
    Button3D(
        onClick = { if (enabled) onClick() },
        modifier = Modifier.defaultMinSize(minWidth = 84.dp),
        style = if (enabled) style else ButtonStyle.Locked,
        contentDescription = description,
        markDisabled = !enabled,
        horizontalPadding = 14.dp,
        totalHeight = 44.dp, // same size as the Sudoku tier PLAY button
        lipHeight = 5.dp,
    ) {
        Text(
            text = text,
            color = if (enabled) style.content else ButtonStyle.Locked.content,
            fontSize = cappedSp(16f),
            fontFamily = FredokaFamily,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(
                lineHeight = 19.sp,
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                ),
                shadow = androidx.compose.ui.graphics.Shadow(Color(0x66000000), androidx.compose.ui.geometry.Offset(0f, 2f), 3f),
            ),
        )
    }
}
