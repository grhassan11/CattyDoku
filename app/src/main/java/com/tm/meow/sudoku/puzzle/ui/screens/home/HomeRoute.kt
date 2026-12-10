package com.tm.meow.sudoku.puzzle.ui.screens.home

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.billing.BillingFailure
import com.tm.meow.sudoku.puzzle.domain.engine.DailyRules
import com.tm.meow.sudoku.puzzle.domain.language.AppLanguages
import com.tm.meow.sudoku.puzzle.ui.components.LocalNavBarOverlap
import com.tm.meow.sudoku.puzzle.ui.components.rememberDailyTap
import com.tm.meow.sudoku.puzzle.ui.screens.profile.EditNameDialog
import com.tm.meow.sudoku.puzzle.ui.screens.profile.ProfileSheet
import com.tm.meow.sudoku.puzzle.ui.screens.profile.ProfileViewModel
import com.tm.meow.sudoku.puzzle.ui.screens.rate.RateUsHost
import com.tm.meow.sudoku.puzzle.ui.screens.rate.RateUsViewModel
import com.tm.meow.sudoku.puzzle.ui.screens.settings.LanguageDialog
import com.tm.meow.sudoku.puzzle.ui.screens.settings.LanguageViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The only place that touches [HomeViewModel]: collects state, refreshes on start (level label and
 * streak change while the game is open), then hands plain state and lambdas to the stateless [HomeScreen].
 * No sfx here. The bottom nav bar + native ad are hosted by AppNavHost (persistent across tabs), not here.
 */
@Composable
fun HomeRoute(
    onPlayLevel: (Int) -> Unit,
    onPlayDaily: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
    rateUsViewModel: RateUsViewModel = hiltViewModel(),
    notificationAskViewModel: NotificationAskViewModel = hiltViewModel(),
    profileViewModel: ProfileViewModel = hiltViewModel(),
    languageViewModel: LanguageViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val errUnavailable = stringResource(R.string.shop_err_unavailable)
    val errNetwork = stringResource(R.string.shop_err_network)
    val errItem = stringResource(R.string.shop_err_item_unavailable)
    val errOwned = stringResource(R.string.shop_err_already_owned)
    val errGeneric = stringResource(R.string.shop_err_generic)
    // Locked node tap: one Toast at a time (cancel the previous so rapid taps never stack).
    val context = LocalContext.current
    val lockedHint = stringResource(R.string.world_node_locked_toast)
    val lockedToast = remember { arrayOfNulls<Toast>(1) }
    val onLockedNodeClick = remember(context, lockedHint) {
        {
            lockedToast[0]?.cancel()
            lockedToast[0] = Toast.makeText(context, lockedHint, Toast.LENGTH_SHORT).also { it.show() }
        }
    }

    // After Home's first drawn frame: low-priority art pre-warm (tiers 2 + 3). Fire-and-forget, idempotent.
    LaunchedEffect(viewModel) {
        withFrameNanos { }
        viewModel.onHomeDrawn()
    }

    // Remove ads badge could not open the Play sheet: tell the player instead of failing silently.
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.RemoveAdsFailed -> {
                    val text = when (event.failure) {
                        BillingFailure.SERVICE_DISCONNECTED,
                        BillingFailure.SERVICE_UNAVAILABLE,
                        BillingFailure.BILLING_UNAVAILABLE,
                        -> errUnavailable
                        BillingFailure.NETWORK -> errNetwork
                        BillingFailure.ITEM_UNAVAILABLE -> errItem
                        BillingFailure.ALREADY_OWNED -> errOwned
                        else -> errGeneric
                    }
                    snackbarHostState.currentSnackbarData?.dismiss()
                    launch { snackbarHostState.showSnackbar(text) }
                }
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.refresh()
        languageViewModel.refresh() // may have changed in Settings or the system per-app picker
        // Home is a safe boundary for the one-time Rate us prompt. Short delay: a resume App Open ad (if any) starts
        // first, and the policy then sees it (full-screen flag / ad gap) and holds the prompt back.
        scope.launch {
            delay(RATE_US_CHECK_DELAY_MS)
            rateUsViewModel.tryShow()
        }
    }
    // First Home entry: ask POST_NOTIFICATIONS once via the system dialog (API 33+ only). The launcher stays here (needs the
    // Activity result registry). claimAsk() suspends while the UMP form or a full-screen ad is up and saves the "asked" flag
    // before returning true, so denial is never re-prompted. The effect restarts per resume; once asked it returns false.
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationAskViewModel.onResult(granted)
    }
    var resumed by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed = true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { resumed = false }
    LaunchedEffect(resumed) {
        if (resumed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && notificationAskViewModel.claimAsk()) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // System Back on Home asks before leaving. Disabled while the level sheet or the exit sheet is open (a sheet consumes
    // Back itself); later-registered BackHandlers (Rate us dialog) take priority over this one.
    val profile by profileViewModel.profile.collectAsStateWithLifecycle()
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var showEditName by rememberSaveable { mutableStateOf(false) }
    var showExit by rememberSaveable { mutableStateOf(false) }
    var showLanguage by rememberSaveable { mutableStateOf(false) }
    val languageTag by languageViewModel.languageTag.collectAsStateWithLifecycle()
    BackHandler(enabled = !showExit && state.levelSheet == null && !showProfile) { showExit = true }

    val onDailyClick = rememberDailyTap(state.daily, snackbarHostState, onPlayDaily)
    Box(modifier.fillMaxSize()) {
    HomeScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onNodeClick = viewModel::onNodeSelected,
        onSheetDismiss = viewModel::onSheetDismissed,
        onPlayLevel = { lvl ->
            viewModel.onSheetDismissed()
            onPlayLevel(lvl)
        },
        onRestartLevel = { lvl ->
            viewModel.onSheetDismissed()
            viewModel.onRestartLevel(lvl) { onPlayLevel(lvl) }
        },
        onDailyClick = onDailyClick,
        profile = profile,
        onProfileClick = { showProfile = true },
        bottomOverlap = LocalNavBarOverlap.current,
        onRemoveAds = viewModel::onRemoveAdsClick,
        onLanguage = { showLanguage = true },
        languageTag = languageTag,
        onLockedNodeClick = onLockedNodeClick,
        modifier = Modifier.fillMaxSize(),
    )
    profile?.let { p ->
        if (showProfile) {
            ProfileSheet(
                profile = p,
                onSelectAvatar = profileViewModel::onSelectAvatar,
                onEditName = { showEditName = true },
                onDismiss = { showProfile = false; showEditName = false },
            )
        }
        if (showProfile && showEditName) {
            EditNameDialog(
                currentName = p.username,
                onSave = { name ->
                    profileViewModel.onSaveUsername(name)
                    showEditName = false
                },
                onDismiss = { showEditName = false },
            )
        }
    }
    if (showLanguage) {
        LanguageDialog(
            languages = AppLanguages.ALL,
            currentTag = languageTag,
            onConfirm = { tag ->
                // Close first: applying the locale recreates the activity, and the dialog flag is saved state.
                showLanguage = false
                languageViewModel.onLanguageConfirmed(tag)
            },
            onDismiss = { showLanguage = false },
        )
    }
    // One-time Rate us dialog (last child = on top of Home).
    RateUsHost(rateUsViewModel, snackbarHostState)
    if (showExit) {
        ExitSheet(
            onRateStar = { stars ->
                // Store / feedback email opens next: close the sheet so it is gone when the user returns.
                showExit = false
                rateUsViewModel.onExitSheetStar(stars)
            },
            onDismiss = { showExit = false },
            showRemoveAds = state.removeAdsBadgeVisible,
            onRemoveAds = {
                showExit = false
                viewModel.onRemoveAdsClick()
            },
            onExit = {
                showExit = false
                onExit()
            },
        )
    }
    }
}

/** Wait before checking the Rate us prompt on Home start (lets a resume App Open ad begin first). */
private const val RATE_US_CHECK_DELAY_MS = 1_500L
