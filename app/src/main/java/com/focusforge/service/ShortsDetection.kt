package com.focusforge.service

private const val YOUTUBE_ID = "com.google.android.youtube:id/"
private const val TAB = YOUTUBE_ID + "pivot_bar_tab_shorts"
private const val RECYCLER = YOUTUBE_ID + "reel_recycler"
private const val PLAYER = YOUTUBE_ID + "reel_player_page_container"
private const val WATCH = YOUTUBE_ID + "reel_watch_fragment_root"

internal val SHORTS_VIEW_IDS = setOf(TAB, RECYCLER, PLAYER, WATCH)

/** Called on visible nodes only. A Shorts shelf on Home can extend outside the viewport. */
internal fun matchesShortsView(
    viewId: String,
    top: Int,
    bottom: Int,
    screenHeight: Int,
    selected: Boolean
): Boolean {
    val visibleHeight = minOf(bottom, screenHeight) - maxOf(0, top)
    if (screenHeight <= 0 || visibleHeight <= 0) return false
    return when (viewId) {
        TAB -> selected
        RECYCLER -> visibleHeight >= screenHeight * 0.65f
        PLAYER, WATCH -> true
        else -> false
    }
}
