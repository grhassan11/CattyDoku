package com.tm.meow.sudoku.puzzle.ui.screens.home

import com.tm.meow.sudoku.puzzle.ui.theme.FredokaFamily
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import com.tm.meow.sudoku.puzzle.ui.preload.cachedPainterResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.components.homeBackground
import com.tm.meow.sudoku.puzzle.ui.screens.home.worlds.WorldMap
import com.tm.meow.sudoku.puzzle.ui.screens.home.worlds.WorldThemes
import com.tm.meow.sudoku.puzzle.domain.model.PlayerProfile
import com.tm.meow.sudoku.puzzle.ui.components.DailyChallengeCard
import com.tm.meow.sudoku.puzzle.ui.screens.profile.ProfileChip
import com.tm.meow.sudoku.puzzle.ui.components.DownsampledIconImage
import com.tm.meow.sudoku.puzzle.ui.components.IconArt
import com.tm.meow.sudoku.puzzle.ui.components.IconImage
import com.tm.meow.sudoku.puzzle.ui.components.Button3D
import com.tm.meow.sudoku.puzzle.ui.components.ButtonStyle
import com.tm.meow.sudoku.puzzle.ui.components.rememberPressScale
import com.tm.meow.sudoku.puzzle.ui.components.rememberTapClick
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

private val ButtonMaxWidth = 360.dp

/** Below this width (small phone / large display size) the top bar, gaps and Daily pill use a compact look; at or above it nothing changes. */
private val CompactBelow = 340.dp

/** Space kept free at the bottom of the trail band / jump pill for the pinned Daily card (56 dp min height + 6 dp gap + breathing room). */
private val DailyCardReserve = 68.dp

/**
 * Stateless home screen: state in, lambdas out. No ViewModel here. [onNodeClick] = a done / current node was tapped (opens the level sheet), [onSheetDismiss] = sheet closed,
 * [onPlayLevel] = the sheet's Play / Replay button, [profile] = top-left profile chip (null until loaded), [onProfileClick] = opens the profile sheet, [bottomOverlap] = height of the nav bar the map draws under (shell), [onDailyClick] = the pinned Daily Challenge card ([HomeUiState.daily]).
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    snackbarHostState: SnackbarHostState,
    onNodeClick: (Int) -> Unit,
    onSheetDismiss: () -> Unit,
    onPlayLevel: (Int) -> Unit,
    onDailyClick: () -> Unit,
    profile: PlayerProfile?,
    onProfileClick: () -> Unit,
    bottomOverlap: Dp,
    modifier: Modifier = Modifier,
    onRemoveAds: () -> Unit = {},
    onRestartLevel: (Int) -> Unit = {},
    onLanguage: () -> Unit = {},
    languageTag: String = "en",
    onLockedNodeClick: () -> Unit = {},
) {
    // Bottom nav bar + native ad are hosted OUTSIDE the NavHost (AppNavHost chrome), which owns the bottom inset: content keeps status bar + side insets.
    val contentInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    // Trail band = the free space between the Shop row and the Daily pill, measured from the overlay itself so it
    // follows font scale, a hidden pill (Daily done) and small screens. Map-relative px; 0 height = not measured yet.
    var mapTopPx by remember { mutableFloatStateOf(0f) }
    var bandTopPx by remember { mutableFloatStateOf(0f) }
    var bandBottomPx by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val bandTop = with(density) { (bandTopPx - mapTopPx).coerceAtLeast(0f).toDp() }
    val bandHeight = with(density) { (bandBottomPx - bandTopPx).coerceAtLeast(0f).toDp() }
    // Theme index of the world under the viewport centre (-1 = map not reported yet). Read only by WorldNameLabel, so a
    // world change recomposes just the label, not this screen.
    var worldIndex by remember { mutableIntStateOf(-1) }
    // The persistent nav bar sits below this screen, so the jump pill only needs a small gap above the map bottom.

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .homeBackground(),
    ) {
        // Captured here: nested Box / Column scopes are @LayoutScopeMarker, so maxWidth can't be read implicitly from inside them.
        val screenWidth = maxWidth
        val compact = screenWidth < CompactBelow
        val gap = if (compact) 4.dp else 8.dp
        val topBarHeight = if (compact) 56.dp else 64.dp
        Column(Modifier.fillMaxSize()) {
            // Map region = everything above the native ad slot. The world map is full-bleed (behind the status bar and
            // the side/bottom insets); the controls are overlays on top, padded by contentInsets exactly as before.
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        mapTopPx = it.positionInRoot().y
                    },
            ) {
                WorldMap(
                    map = state.worldMap,
                    bandTop = bandTop,
                    bandHeight = bandHeight,
                    onNodeClick = onNodeClick,
                    onLockedNodeClick = onLockedNodeClick,
                    onWorldChange = { worldIndex = it },
                    jumpPill = { direction, onJump ->
                        JumpToCurrentPill(
                            direction = direction,
                            worldIndex = { worldIndex },
                            onClick = onJump,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp + DailyCardReserve + bottomOverlap),
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                // Controls + sticky tabs stacked over the full-height world backdrop, so the tabs row sits on the environment.
                Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                // The badge is as wide as its translated title needs, up to a cap that leaves the profile chip some room.
                val badgeLayout = rememberRemoveAdsBadgeLayout(
                    title = stringResource(R.string.home_remove_ads),
                    maxWidth = (screenWidth - 144.dp).coerceAtMost(240.dp),
                )
                Column(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(contentInsets)
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(gap))
                    // Top row (same 56dp height the old streak chip row had, so the world pill + trail band do not shift): profile chip
                    // top-left. Width is capped so it never runs under the Remove ads badge (top-right, 8dp from the edge).
                    Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp), contentAlignment = Alignment.CenterStart) {
                        if (profile != null) {
                            ProfileChip(
                                profile = profile,
                                onClick = onProfileClick,
                                modifier = Modifier.widthIn(max = (screenWidth - 32.dp - (badgeLayout.width + 16.dp)).coerceAtLeast(96.dp)),
                            )
                        }
                    }
                    // World-name pill on its own row under the top bar, at the true horizontal centre. The row keeps a
                    // 48 dp minimum height so the trail band does not shift while the pill is not yet shown.
                    Spacer(Modifier.height(gap))
                    Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp), contentAlignment = Alignment.Center) {
                        // Capped so a long world name never runs under the language button (right edge, same row).
                        WorldNameLabel(worldIndex = { worldIndex }, modifier = Modifier.widthIn(max = screenWidth - 144.dp))
                        // Language shortcut: same row, right edge.
                        LanguageButton(
                            languageTag = languageTag,
                            onClick = onLanguage,
                            size = if (compact) 34.dp else 36.dp,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                    // Trail band: transparent, just measured. The map draws its trail + nodes inside it.
                    Spacer(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onGloballyPositioned {
                                val r = it.boundsInRoot()
                                bandTopPx = r.top
                                bandBottomPx = r.bottom
                            },
                    )
                    Spacer(Modifier.height((if (compact) 8.dp else 12.dp) + DailyCardReserve + bottomOverlap))
                }
                // Floating remove-ads badge: top-right, level with the top bar (Settings moved to the bottom nav bar).
                // AnimatedVisibility is unusable here: this Box sits inside a Column, so the ColumnScope overload wins and the
                // scope marker rejects it. A plain alpha fade does the same job.
                val badgeAlpha by animateFloatAsState(if (state.removeAdsBadgeVisible) 1f else 0f, label = "removeAdsBadgeAlpha")
                if (badgeAlpha > 0f) {
                    RemoveAdsBadge(layout = badgeLayout, onClick = onRemoveAds, modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(contentInsets)
                        .padding(end = 8.dp, top = gap)
                        .graphicsLayer { alpha = badgeAlpha })
                }
                }
                }
            }
        }

        // Daily Challenge card pinned to the bottom of the Home content, just above the persistent nav bar (whose Home icon overhang
        // lives inside the bar's own top padding, so a small bottom gap is enough).
        DailyChallengeCard(
            daily = state.daily,
            onClick = onDailyClick,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = screenWidth - 32.dp) // wraps its content; the cap keeps a large font scale from overflowing
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(start = 12.dp, end = 12.dp, bottom = 6.dp + bottomOverlap),
        )

        state.levelSheet?.let { sheet ->
            LevelSheet(sheet = sheet, onDismiss = onSheetDismiss, onPlay = onPlayLevel, onRestart = onRestartLevel)
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(top = 72.dp, start = 16.dp, end = 16.dp),
        )
    }
}

/**
 * "Jump to current level" pill, shown while the current node is scrolled off screen ([direction] != 0: -1 = it lies to the
 * left, +1 = right; the arrow points that way). Coloured from the displayed world's theme like the world-name pill.
 * [direction] is read here only, so a flip recomposes just this pill.
 */
@Composable
private fun JumpToCurrentPill(
    direction: () -> Int,
    worldIndex: () -> Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dir = direction()
    val last = remember { intArrayOf(1) }
    if (dir != 0) last[0] = dir // keep the arrow stable during the exit animation
    val pointsLeft = last[0] < 0
    AnimatedVisibility(
        visible = dir != 0,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        val theme = WorldThemes.forThemeIndex(worldIndex().coerceAtLeast(0))
        val label = stringResource(R.string.home_jump_to_current)
        val arrow: @Composable (Boolean) -> Unit = { flip ->
            IconImage(
                R.drawable.ic_back,
                size = 18.dp,
                tint = theme.pillText,
                modifier = Modifier.graphicsLayer { scaleX = if (flip) -1f else 1f },
            )
        }
        Row(
            Modifier
                .shadow(2.dp, CircleShape)
                .background(theme.pillFill, CircleShape)
                .border(1.5.dp, theme.pillBorder, CircleShape)
                .clip(CircleShape)
                .defaultMinSize(minHeight = 48.dp)
                .semantics(mergeDescendants = true) { contentDescription = label }
                .clickable(role = Role.Button, onClick = rememberTapClick(onClick))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pointsLeft) arrow(false)
            Text(
                label,
                color = theme.pillText,
                style = MaterialTheme.typography.titleSmall,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FredokaFamily,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (!pointsLeft) arrow(true)
        }
    }
}

/**
 * Name of the world under the viewport centre, on a soft pill tinted from that world's [WorldTheme] (pastel fill, deep
 * same-hue text, soft ring, light shadow) so it stays readable on every backdrop. Crossfades when the world changes.
 */
@Composable
private fun WorldNameLabel(worldIndex: () -> Int, modifier: Modifier = Modifier) {
    Crossfade(targetState = worldIndex(), modifier = modifier, label = "worldName") { index ->
        if (index >= 0) {
            val theme = WorldThemes.forThemeIndex(index)
            val description = stringResource(R.string.home_world_name_description, theme.name)
            // Themed glass pill: world-tinted translucent fill, white hairline, accent dot, deep world-hue text.
            Row(
                Modifier
                    .shadow(2.dp, CircleShape)
                    .background(theme.pillFill.copy(alpha = 0.75f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { contentDescription = description },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(10.dp).background(theme.accent, CircleShape).border(1.dp, Color.White, CircleShape))
                Text(
                    theme.name,
                    color = theme.pillText,
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FredokaFamily,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

@Composable
internal fun SettingsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.home_settings)
    val tapClick = rememberTapClick(onClick)
    val source = remember { MutableInteractionSource() }
    val scale = rememberPressScale(source)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(48.dp)
            .shadow(2.dp, CircleShape)
            .clip(CircleShape)
            .background(GameColors.Card)
            .semantics { contentDescription = description }
            .clickable(interactionSource = source, indication = ripple(), role = Role.Button, onClick = tapClick),
        contentAlignment = Alignment.Center,
    ) {
        IconImage(R.drawable.ic_settings, size = 26.dp, tint = GameColors.Wordmark)
    }
}

@Composable
internal fun ShopButton(onClick: () -> Unit, modifier: Modifier = Modifier, boxSize: Dp = 48.dp, iconSize: Dp = 40.dp) {
    val description = stringResource(R.string.home_shop)
    val tapClick = rememberTapClick(onClick)
    val source = remember { MutableInteractionSource() }
    val scale = rememberPressScale(source)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(boxSize)
            .semantics { contentDescription = description }
            .clickable(interactionSource = source, indication = ripple(bounded = false), role = Role.Button, onClick = tapClick),
        contentAlignment = Alignment.Center,
    ) {
        DownsampledIconImage(IconArt.Store, size = iconSize)
    }
}

/**
 * Floating "Remove ads" badge ([RemoveAdsBadgeArt], 56 dp high and as wide as its title needs, translated lettering, >= 48 dp touch target). Opens the Play
 * sheet for the Forever product directly.
 */
@Composable
private fun RemoveAdsBadge(layout: RemoveAdsBadgeLayout, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.home_remove_ads)
    val tapClick = rememberTapClick(onClick)
    val source = remember { MutableInteractionSource() }
    val scale = rememberPressScale(source)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(width = layout.width, height = RemoveAdsBadgeHeight)
            .semantics { contentDescription = description }
            .clickable(interactionSource = source, indication = ripple(bounded = false), role = Role.Button, onClick = tapClick),
        contentAlignment = Alignment.Center,
    ) {
        RemoveAdsBadgeArt(layout)
    }
}

/** Flag of the app language in effect (`IconArt.flagFor`) with a white stroke and drop shadow. Opens the app language dialog. */
@Composable
private fun LanguageButton(languageTag: String, onClick: () -> Unit, size: Dp, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.language_title)
    val tapClick = rememberTapClick(onClick)
    val source = remember { MutableInteractionSource() }
    val scale = rememberPressScale(source)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(48.dp) // touch target only, nothing drawn; [size] is the flag inside it
            .semantics { contentDescription = description }
            .clickable(interactionSource = source, indication = ripple(bounded = false, radius = 24.dp), role = Role.Button, onClick = tapClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            cachedPainterResource(IconArt.flagFor(languageTag)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size + FlagStroke * 2)
                .shadow(6.dp, CircleShape)
                .background(GameColors.Card) // shows only as the white stroke around the round art
                .padding(FlagStroke),
        )
    }
}

private val FlagStroke = 2.dp
