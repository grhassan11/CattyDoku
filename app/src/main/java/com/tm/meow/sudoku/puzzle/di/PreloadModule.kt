package com.tm.meow.sudoku.puzzle.di

import com.tm.meow.sudoku.puzzle.domain.startup.WarmAssets
import com.tm.meow.sudoku.puzzle.ui.preload.AssetPreloader
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Domain [WarmAssets] -> Android art pre-warm. The impl is @Singleton itself. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PreloadModule {
    @Binds abstract fun bindWarmAssets(impl: AssetPreloader): WarmAssets
}
