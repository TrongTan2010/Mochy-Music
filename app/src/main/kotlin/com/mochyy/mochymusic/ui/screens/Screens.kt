// Screens.kt

package com.mochyy.mochymusic.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.mochyy.mochymusic.R

@Immutable
sealed class Screens(
    @StringRes val titleId: Int,
    val iconIdInactive: Int,
    val iconIdActive: Int,
    val route: String,
    @StringRes val navLabelId: Int = titleId,
) {
    object Home : Screens(
        titleId = R.string.home,
        iconIdInactive = R.raw.home,
        iconIdActive = R.raw.home_filled,
        route = "home",
        navLabelId = R.string.nav_tab_home,
    )

    object Search : Screens(
        titleId = R.string.search,
        iconIdInactive = R.raw.search,
        iconIdActive = R.raw.search,
        route = "search_input",
        navLabelId = R.string.nav_tab_search,
    )

    object Library : Screens(
        titleId = R.string.your_library,
        iconIdInactive = R.raw.lib,
        iconIdActive = R.raw.lib_fill,
        route = "library",
        navLabelId = R.string.nav_tab_library,
    )

    object Settings : Screens(
        titleId = R.string.settings,
        iconIdInactive = R.drawable.person,
        iconIdActive = R.drawable.person,
        route = "settings",
        navLabelId = R.string.nav_tab_personal,
    )

    companion object {
        val MainScreens = listOf(Home, Search, Library, Settings)
    }
}

enum class NavigationTab {
    HOME, SEARCH
}

enum class DarkMode {
    AUTO, ON, OFF
}

enum class LyricsPosition {
    LEFT, CENTER, RIGHT
}

enum class OptionStats {
    WEEKS, MONTHS, YEARS, CONTINUOUS
}
