package com.tm.meow.sudoku.puzzle.ui.screens.profile

import androidx.annotation.DrawableRes
import com.tm.meow.sudoku.puzzle.R
import com.tm.meow.sudoku.puzzle.domain.model.ProfileRules

private val Avatars = intArrayOf(
    R.drawable.avatar_01, R.drawable.avatar_02, R.drawable.avatar_03, R.drawable.avatar_04, R.drawable.avatar_05,
    R.drawable.avatar_06, R.drawable.avatar_07, R.drawable.avatar_08, R.drawable.avatar_09, R.drawable.avatar_10,
    R.drawable.avatar_11, R.drawable.avatar_12, R.drawable.avatar_13, R.drawable.avatar_14, R.drawable.avatar_15,
    R.drawable.avatar_16, R.drawable.avatar_17, R.drawable.avatar_18, R.drawable.avatar_19, R.drawable.avatar_20,
)

/** Avatar drawable for [id] (1..[ProfileRules.AVATAR_COUNT]); an invalid id is clamped into range. */
@DrawableRes
fun avatarRes(id: Int): Int = Avatars[id.coerceIn(1, ProfileRules.AVATAR_COUNT) - 1]
