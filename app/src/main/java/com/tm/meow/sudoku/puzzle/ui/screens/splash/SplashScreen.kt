package com.tm.meow.sudoku.puzzle.ui.screens.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.ui.components.AppTitleLogo
import com.tm.meow.sudoku.puzzle.ui.components.CatIcon
import com.tm.meow.sudoku.puzzle.ui.components.preloadHeadingArt
import com.tm.meow.sudoku.puzzle.ui.theme.GameColors

/** Stateless in-app splash: cat mark, wordmark, one tagline, indeterminate loader. No inputs: it only waits. */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    val loading = stringResource(R.string.splash_loading)
    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(appContext) { preloadHeadingArt(appContext) }
    Column(
        modifier
            .fillMaxSize()
            .background(GameColors.ScreenBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CatIcon(size = 96.dp)
        AppTitleLogo(modifier = Modifier.fillMaxWidth(0.85f).padding(top = 8.dp))
        Text(
            text = stringResource(R.string.splash_tagline),
            modifier = Modifier.padding(top = 24.dp),
            color = GameColors.Body,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 3,
        )
        CircularProgressIndicator(
            modifier = Modifier
                .padding(top = 40.dp)
                .size(36.dp)
                .semantics { contentDescription = loading },
            color = GameColors.Primary,
            trackColor = GameColors.Disabled,
            strokeWidth = 4.dp,
        )
    }
}
