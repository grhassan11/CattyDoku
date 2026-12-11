package com.tm.meow.sudoku.puzzle.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.compose.currentBackStackEntryAsState
import com.tm.meow.sudoku.puzzle.domain.analytics.AttemptMode
import com.tm.meow.sudoku.puzzle.ui.ads.LevelsHomeAdsViewModel
import com.tm.meow.sudoku.puzzle.ui.components.NavDailyViewModel
import com.tm.meow.sudoku.puzzle.ui.components.NavTab
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import com.tm.meow.sudoku.puzzle.ui.components.LocalNavBarOverlap
import com.tm.meow.sudoku.puzzle.ui.components.LocalOverlayHost
import com.tm.meow.sudoku.puzzle.ui.components.LocalUiScreen
import com.tm.meow.sudoku.puzzle.ui.components.OverlayHost
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tm.meow.sudoku.puzzle.domain.model.Booster
import com.tm.meow.sudoku.puzzle.domain.startup.StartFlow
import com.tm.meow.sudoku.puzzle.domain.startup.StartStep
import com.tm.meow.sudoku.puzzle.ui.components.NavBarActions
import com.tm.meow.sudoku.puzzle.ui.screens.about.AboutRoute
import com.tm.meow.sudoku.puzzle.ui.screens.game.GameRoute
import com.tm.meow.sudoku.puzzle.ui.screens.game.GameViewModel
import com.tm.meow.sudoku.puzzle.ui.screens.home.HomeRoute
import com.tm.meow.sudoku.puzzle.ui.screens.home.StreakRoute
import com.tm.meow.sudoku.puzzle.ui.screens.settings.SettingsRoute
import com.tm.meow.sudoku.puzzle.ui.screens.shop.ShopRoute
import com.tm.meow.sudoku.puzzle.ui.screens.shop.ShopUiMapper
import com.tm.meow.sudoku.puzzle.ui.screens.splash.SplashRoute
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.entry.SudokuEntryRoute
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.game.SudokuGameRoute
import com.tm.meow.sudoku.puzzle.ui.screens.sudoku.tutorial.SudokuTutorialRoute
import com.tm.meow.sudoku.puzzle.ui.screens.tutorial.TutorialRoute
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/**
 * Flow: system splash -> in-app splash (UMP consent + ads init gate it, every launch) -> tutorial (until done)
 * -> home (asks POST_NOTIFICATIONS once on first entry, API 33+) -> game. The order and which
 * steps apply live in the pure StartFlow. Every start step pops itself off the stack, so back never
 * returns to splash / tutorial and system back on Home exits the app.
 */
object Routes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val GAME = "game"

    /** Same destination as [GAME] with the Daily Challenge mode argument (read by GameViewModel via SavedStateHandle). */
    const val DAILY = "game?daily=true"

    /** Graph pattern: optional `daily` (default false) and `level` (default 0 = resolve), so plain "game" still resolves. */
    internal const val GAME_PATTERN = "game?daily={daily}&level={level}"

    /** Same destination as [GAME], opening exactly [level] (Home map: current node = play, finished node = replay). */
    fun gameLevel(level: Int): String = "$GAME?level=$level"
    const val TUTORIAL = "tutorial"

    /** Full-screen Daily Streak (opened from the Home streak chip). */
    const val STREAK = "streak"

    /** Shop. Optional `section` arg (cat / hint / mouse) lands on that pack section. Plain "shop" = top. */
    const val SHOP = "shop"
    internal const val SHOP_PATTERN = "shop?section={section}"
    internal const val ARG_SHOP_SECTION = "section"

    /** Full-screen Settings (from Home only; in a game, Settings is a dialog on the game screen). */
    const val SETTINGS = "settings"

    /** Full-screen About (from Settings). */
    const val ABOUT = "about"

    /** Sudoku entry screen (difficulty picker). Opened from the Home Sudoku tab. */
    const val SUDOKU = "sudoku"
    /**
     * Sudoku tutorial (2 lessons) of one board size. Args: `size` = SudokuSize.name (required path segment); `next` = SudokuTier.name
     * of the game to open when the tutorial ends (empty = just pop back, used by the game "?"); `resume` = that game's resume flag.
     * First play of a size: opened by the entry screen. Re-opened from the game "?". Mode-local, not in StartFlow.
     */
    const val SUDOKU_TUTORIAL_PATTERN = "sudoku_tutorial/{size}?next={next}&resume={resume}"
    const val ARG_SUDOKU_TUTORIAL_SIZE = "size"
    const val ARG_SUDOKU_TUTORIAL_NEXT = "next"
    const val ARG_SUDOKU_TUTORIAL_RESUME = "resume"

    /** [sizeId] = SudokuSize.name. [nextTierId] = SudokuTier.name to open after the tutorial, or empty to return to the caller. */
    fun sudokuTutorial(sizeId: String, nextTierId: String = "", resume: Boolean = true): String =
        "sudoku_tutorial/$sizeId?next=$nextTierId&resume=$resume"

    /** Sudoku game route. Args: `tier` = SudokuTier.name (required path segment), `resume` (default true). */
    const val SUDOKU_GAME_PATTERN = "sudoku_game/{tier}?resume={resume}"
    const val ARG_SUDOKU_TIER = "tier"
    const val ARG_SUDOKU_RESUME = "resume"

    /** [tierId] = SudokuTier.name. [resume] false = the entry just cleared the save and wants a fresh puzzle. */
    fun sudokuGame(tierId: String, resume: Boolean = true): String = "sudoku_game/$tierId?resume=$resume"

    /** Shop opened from a booster dialog: scroll to the matching pack section. */
    fun shopFor(booster: Booster): String = "$SHOP?$ARG_SHOP_SECTION=${ShopUiMapper.argFor(booster)}"
}

/** Leave [from] (removed from the back stack, inclusive) for [step]. */
private fun NavHostController.goTo(step: StartStep, from: String) {
    navigate(routeFor(step)) {
        popUpTo(from) { inclusive = true }
        launchSingleTop = true
    }
}
/**
 * Pop only while the top entry is RESUMED. During a pop/push transition the leaving screen is still on screen and tappable;
 * a second Back tap there would pop the next entry too (Home), leaving an empty back stack = blank screen.
 */
private fun NavHostController.popIfResumed() {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) popBackStack()
}

/** Act once the top entry is STARTED or later: a tab tap during the enter transition must not be dropped (navigate is single-top, so repeats are safe). */
private inline fun NavHostController.ifResumed(block: () -> Unit) {
    if (currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true) block()
}

/**
 * Bottom-bar tab switch from a non-Home screen: everything above Home is dropped, then [route] is pushed on top of Home
 * (single top). The back stack never grows past Home + one tab screen, and Back from a tab returns to Home.
 */
private fun NavHostController.tabTo(route: String) = ifResumed {
    navigate(route) {
        popUpTo(Routes.HOME) { inclusive = false }
        launchSingleTop = true
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
fun AppNavHost(
    modifier: Modifier = Modifier,
    startViewModel: AppStartViewModel = hiltViewModel(),
) {
    val startInputs by startViewModel.startInputs.collectAsStateWithLifecycle()
    val inputs = startInputs
    if (inputs == null) {
        // System splash is held until this resolves (MainActivity); cream frame is only a safety net.
        Box(modifier.fillMaxSize().background(GameColors.ScreenBackground))
        return
    }

    val navController = rememberNavController()
    val hostActivity = LocalContext.current.findHostActivity()
    // Restored back stack (process death) has no splash, so consent + ads init would never run: run them once when resumed.
    val startupRecovery: StartupRecoveryViewModel = hiltViewModel()
    LifecycleResumeEffect(navController, startupRecovery) {
        startupRecovery.onResumed(navController.currentBackStackEntry?.destination?.route)
        onPauseOrDispose { }
    }
    // screen_view per destination change. The VM dedupes, so rotation (listener re-attach) does not re-log.
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            startViewModel.onDestinationChanged(destination.route)
            // Settings (+ About) block app-open; evaluated only at the foreground moment, so leaving Settings re-allows it.
            startupRecovery.onDestinationChanged(destination.route)
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
            startupRecovery.onDestinationChanged(null)
        }
    }
    // Persistent bottom chrome (nav bar + ONE shared native ad). Hosted here, OUTSIDE the NavHost, so a tab switch only swaps
    // the content above it. Shown on the top-level tabs only: Home, Sudoku entry, Settings, Store (Store without a `section`
    // arg; Store opened from a game booster dialog is a detour and has no bar). Hidden on splash / tutorial / game / etc.
    val backStackEntry by navController.currentBackStackEntryAsState()
    val selectedTab: NavTab? = when (backStackEntry?.destination?.route) {
        Routes.HOME -> NavTab.HOME
        Routes.SUDOKU -> NavTab.SUDOKU
        Routes.SETTINGS -> NavTab.SETTINGS
        Routes.STREAK -> NavTab.STREAK
        Routes.SHOP_PATTERN ->
            if (backStackEntry?.arguments?.getString(Routes.ARG_SHOP_SECTION) == null) NavTab.STORE else null
        else -> null
    }
    val chromeVisible = selectedTab != null
    val adsViewModel: LevelsHomeAdsViewModel = hiltViewModel()
    val navDaily: NavDailyViewModel = hiltViewModel()
    val adSlot by adsViewModel.slot.collectAsStateWithLifecycle()
    val adSize by adsViewModel.slotSize.collectAsStateWithLifecycle()
    val streak by navDaily.streak.collectAsStateWithLifecycle()
    // Measured nav bar height (incl. its bottom inset when there is no ad). On every chrome screen the content area is extended by this much so each
    // screen's own background draws under the bar down to the ad's top edge; screens get the same amount via LocalNavBarOverlap.
    var navBarPx by remember { mutableIntStateOf(0) }
    val homeOverlapPx = if (chromeVisible) navBarPx else 0
    val homeOverlap = with(LocalDensity.current) { homeOverlapPx.toDp() }
    // Chrome appears (Home reached, back from game / tutorial / About): load the ad (idempotent: keeps a fresh one) + re-read the
    // daily. Chrome disappears (game etc.): destroy the ad; a fresh one loads on return. Tab switches do NOT re-run this.
    LaunchedEffect(chromeVisible) {
        if (chromeVisible) {
            navDaily.refresh()
            adsViewModel.onScreenStart()
        } else {
            adsViewModel.release()
        }
    }
    // App back to foreground on a tab: refresh an expired / failed ad and the daily date.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (chromeVisible) {
            navDaily.refresh()
            adsViewModel.onScreenStart()
        }
    }
    // Settings opened from the Sudoku tab hides "How to Play" (Levels tutorial): remember where the tap came from.
    var settingsFromSudoku by rememberSaveable { mutableStateOf(false) }
    val navBarActions = NavBarActions(
        onStore = { navController.tabTo(Routes.SHOP) },
        onStreak = { navController.ifResumed { navController.navigate(Routes.STREAK) { launchSingleTop = true } } },
        onHome = {
            if (selectedTab == NavTab.SUDOKU) navDaily.onModeTab(AttemptMode.LEVELS)
            navController.ifResumed { navController.popBackStack(Routes.HOME, inclusive = false) }
        },
        onSudoku = {
            navDaily.onModeTab(AttemptMode.SUDOKU)
            navController.tabTo(Routes.SUDOKU)
        },
        onSettings = {
            settingsFromSudoku = selectedTab == NavTab.SUDOKU
            navController.tabTo(Routes.SETTINGS)
        },
    )
    // In-screen dialogs draw here, after the chrome, so their scrim covers the nav bar too.
    val overlayHost = remember { OverlayHost() }
    Box(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
    CompositionLocalProvider(
        LocalNavBarOverlap provides homeOverlap,
        LocalOverlayHost provides overlayHost,
        LocalUiScreen provides (screenNameFor(backStackEntry?.destination?.route) ?: ""), // `screen` param of btn_click
    ) {
    NavHost(
        navController = navController,
        startDestination = Routes.SPLASH,
        enterTransition = { fadeIn(tween(120)) },
        exitTransition = { fadeOut(tween(120)) },
        popEnterTransition = { fadeIn(tween(120)) },
        popExitTransition = { fadeOut(tween(120)) },
        // Chrome visible: it owns the bottom system-bar inset, so screens above must not pad for it a second time.
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .layout { measurable, constraints ->
                // Measure taller than the slot (chrome screens only) and place at the top: the extra part draws under the chrome, which is composed after.
                val h = constraints.maxHeight
                val p = measurable.measure(
                    if (homeOverlapPx > 0 && constraints.hasBoundedHeight) constraints.copy(minHeight = h + homeOverlapPx, maxHeight = h + homeOverlapPx) else constraints,
                )
                layout(p.width, if (homeOverlapPx > 0 && constraints.hasBoundedHeight) h else p.height) { p.place(0, 0) }
            }
            .then(if (chromeVisible) Modifier.consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Bottom)) else Modifier),
    ) {
        composable(Routes.SPLASH) {
            SplashRoute(
                onFinished = { navController.goTo(StartFlow.first(inputs), from = Routes.SPLASH) },
            )
        }
        composable(Routes.TUTORIAL) {
            TutorialRoute(
                onFinished = {
                    // Replay from Settings (How to Play): just return there. First run: continue the start flow.
                    if (navController.previousBackStackEntry?.destination?.route == Routes.SETTINGS) {
                        navController.popIfResumed()
                    } else {
                        navController.goTo(StartFlow.after(StartStep.TUTORIAL, inputs), from = Routes.TUTORIAL)
                    }
                },
            )
        }
        composable(Routes.HOME) {
            HomeRoute(
                onPlayLevel = { level -> navController.navigate(Routes.gameLevel(level)) },
                onPlayDaily = {
                    navController.ifResumed {
                        navController.navigate(Routes.DAILY) { popUpTo(Routes.HOME) { inclusive = false } }
                    }
                },
                onExit = { hostActivity?.finish() },
            )
        }
        composable(Routes.SUDOKU) {
            SudokuEntryRoute(
                onOpenGame = { tierId, resume -> navController.navigate(Routes.sudokuGame(tierId, resume)) { launchSingleTop = true } },
                // First play of a size: its tutorial first, then the game replaces the tutorial entry (back from the game = entry).
                onOpenTutorial = { sizeId, tierId, resume ->
                    navController.navigate(Routes.sudokuTutorial(sizeId, tierId, resume)) { launchSingleTop = true }
                },
            )
        }
        composable(
            route = Routes.SUDOKU_TUTORIAL_PATTERN,
            arguments = listOf(
                navArgument(Routes.ARG_SUDOKU_TUTORIAL_SIZE) { type = NavType.StringType },
                navArgument(Routes.ARG_SUDOKU_TUTORIAL_NEXT) {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument(Routes.ARG_SUDOKU_TUTORIAL_RESUME) {
                    type = NavType.BoolType
                    defaultValue = true
                },
            ),
        ) { entry ->
            val nextTier = entry.arguments?.getString(Routes.ARG_SUDOKU_TUTORIAL_NEXT).orEmpty()
            val resume = entry.arguments?.getBoolean(Routes.ARG_SUDOKU_TUTORIAL_RESUME) ?: true
            SudokuTutorialRoute(
                onFinished = {
                    if (nextTier.isEmpty()) {
                        navController.popIfResumed()
                    } else if (navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(Routes.sudokuGame(nextTier, resume)) {
                            popUpTo(Routes.SUDOKU_TUTORIAL_PATTERN) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                },
            )
        }
        composable(
            route = Routes.SUDOKU_GAME_PATTERN,
            arguments = listOf(
                navArgument(Routes.ARG_SUDOKU_TIER) { type = NavType.StringType },
                navArgument(Routes.ARG_SUDOKU_RESUME) {
                    type = NavType.BoolType
                    defaultValue = true
                },
            ),
        ) { entry ->
            SudokuGameRoute(
                onBack = { navController.popIfResumed() },
                onOpenShop = { booster -> navController.navigate(Routes.shopFor(booster)) { launchSingleTop = true } },
                onOpenTutorial = { sizeId ->
                    navController.navigate(Routes.sudokuTutorial(sizeId)) { launchSingleTop = true }
                },
            )
        }
        composable(Routes.STREAK) {
            StreakRoute()
        }
        composable(
            route = Routes.GAME_PATTERN,
            arguments = listOf(
                navArgument(GameViewModel.ARG_DAILY) {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument(GameViewModel.ARG_LEVEL) {
                    type = NavType.IntType
                    defaultValue = 0
                },
            ),
        ) { entry ->
            // Back (system or top bar) pops to Home for both a level and the daily.
            GameRoute(
                onBack = { navController.popIfResumed() },
                // Booster dialog "Get X in Store". The game entry stays on the back stack (state kept); its lifecycle
                // drops to CREATED while Shop is on top, so the game clock pauses (ON_PAUSE) and resumes on return.
                onOpenShop = { booster -> navController.navigate(Routes.shopFor(booster)) { launchSingleTop = true } },
            )
        }
        composable(Routes.SETTINGS) {
            // "How to Play" (Levels tutorial) is shown only when Settings was opened from Levels Home, not from Sudoku Home.
            val fromSudoku = remember { settingsFromSudoku }
            SettingsRoute(
                showHowToPlay = !fromSudoku,
                onHowToPlay = { navController.navigate(Routes.TUTORIAL) { launchSingleTop = true } },
                onAbout = { navController.navigate(Routes.ABOUT) { launchSingleTop = true } },
            )
        }
        composable(Routes.ABOUT) {
            AboutRoute(onBack = { navController.popIfResumed() })
        }
        composable(
            route = Routes.SHOP_PATTERN,
            arguments = listOf(
                navArgument(Routes.ARG_SHOP_SECTION) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            ShopRoute(
                initialSection = ShopUiMapper.boosterFromArg(entry.arguments?.getString(Routes.ARG_SHOP_SECTION)),
                showBack = entry.arguments?.getString(Routes.ARG_SHOP_SECTION) != null, // no nav bar on the detour
                onBack = { navController.popIfResumed() },
            )
        }
    }
    }
    if (selectedTab != null) {
        AppBottomChrome(
            selected = selectedTab,
            streak = streak,
            onNavBarHeight = { navBarPx = it },
            adSlot = adSlot,
            adSize = adSize,
            actions = navBarActions,
        )
    }
    }
    overlayHost.Layers()
    }
}
