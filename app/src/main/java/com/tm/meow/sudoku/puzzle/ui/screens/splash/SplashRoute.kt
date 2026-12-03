package com.tm.meow.sudoku.puzzle.ui.screens.splash

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.tm.meow.sudoku.puzzle.R

/**
 * The only place that touches [SplashViewModel]. [onFinished] = consent + ads init done (or capped), splash ad step over.
 *  - The gate starts once the screen is RESUMED (the UMP form needs a resumed Activity); the call is idempotent.
 *  - Start / stop feed [SplashViewModel.onForeground]: the splash clocks pause while the app is in the background, and the
 *    splash ad's lost-close recovery watches the return.
 *  - Touches are ignored on this window while the splash is up and STARTED (WebView cold init from UMP / GMA can hog the main
 *    thread: queued taps would become an input-dispatch ANR). Always cleared on stop and when the splash leaves composition.
 *    The UMP form and the ad run in their own windows; Back (a key event) is unaffected.
 *  - Back closes the app (the startup work is cancelled with the ViewModel; its cleanup still runs).
 *  - Offline at start: a Toast.
 */
@Composable
fun SplashRoute(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SplashViewModel = hiltViewModel(),
) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val currentContext by rememberUpdatedState(context)

    LifecycleStartEffect(viewModel, activity) {
        viewModel.onForeground(true)
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        onStopOrDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            viewModel.onForeground(false)
        }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.start()
        onPauseOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SplashEvent.Offline -> Toast.makeText(
                    currentContext,
                    currentContext.getString(R.string.splash_internet_off),
                    Toast.LENGTH_LONG,
                ).show()
                SplashEvent.Finished -> currentOnFinished()
            }
        }
    }
    // Back on the splash closes the app.
    BackHandler { activity?.finish() }

    SplashScreen(modifier = modifier)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
