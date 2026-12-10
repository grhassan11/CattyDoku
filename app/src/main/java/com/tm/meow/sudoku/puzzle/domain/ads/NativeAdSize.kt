package com.tm.meow.sudoku.puzzle.domain.ads

/**
 * Size of a native-placement ad slot (remote String keys `*_native_ad_size`). Pure domain, no Android.
 * [SMALL] = Home-style native strip (112dp layout). [XSMALL] = game compact native (88dp layout).
 * [BANNER] = Adaptive Banner (banner unit); the slot loads the banner INSTEAD of the native unit.
 */
enum class NativeAdSize(val remoteValue: String) {
    SMALL("small"),
    XSMALL("xsmall"),
    BANNER("banner"),
    ;

    companion object {
        /** Case-insensitive, trimmed. Null / blank / unknown = [default] (the placement's shipped size). */
        fun parse(raw: String?, default: NativeAdSize): NativeAdSize {
            val v = raw?.trim()?.lowercase() ?: return default
            return entries.firstOrNull { it.remoteValue == v } ?: default
        }
    }
}
