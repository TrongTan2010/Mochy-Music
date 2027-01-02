// AppNavigation.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.lerp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.overlay.overlayEdge
import com.mochyy.mochymusic.ui.screens.Screens
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import com.mochyy.mochymusic.LocalGlassState
import com.mochyy.mochymusic.constants.AppUiLook
import com.mochyy.mochymusic.constants.MiniCapsuleGlassKey
import com.mochyy.mochymusic.ui.holiday.holidayDockSwipeBrush
import com.mochyy.mochymusic.ui.holiday.holidayTetRimFlora
import com.mochyy.mochymusic.ui.holiday.rememberHolidayDockBrushState
import com.mochyy.mochymusic.constants.MiniCapsuleGlassLevel
import com.mochyy.mochymusic.constants.MiniCapsuleSideArcsKey
import com.mochyy.mochymusic.constants.MiniCapsuleSize
import com.mochyy.mochymusic.constants.MiniCapsuleSizeKey
import com.mochyy.mochymusic.constants.MiniCollapsedMode
import com.mochyy.mochymusic.constants.MiniPlayerStyle
import com.mochyy.mochymusic.constants.MiniPlayerStyleKey
import com.mochyy.mochymusic.ui.theme.LocalAppUiLook
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.accentColor
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

@Immutable
private data class NavItemState(
    val isSelected: Boolean,
    val iconRes: Int
)

// navigates to a top level tab exactly the way the navigation bar does, anything jumping to a tab from inside another tab must use this because a plain navigate pushes the page onto the tab you were on and tapping home then restores it, landing you on settings
fun NavController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

// a tap on a tab, another tab switches to it on the page you left it on, the tab you're in goes back to its own page from deeper pages, and already there the page scrolls to its top
fun NavController.onTabTapped(screen: Screens, isSelectedTab: Boolean, scrollToTop: () -> Unit) {
    if (!isSelectedTab) {
        navigateToTab(screen.route)
        return
    }
    if (currentDestination?.route == screen.route) {
        currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
        scrollToTop()
        return
    }
    if (!popBackStack(screen.route, inclusive = false)) navigateToTab(screen.route)
}

@Stable
private fun isRouteSelected(currentRoute: String?, screenRoute: String, navigationItems: List<Screens>): Boolean {
    if (currentRoute == null) return false
    if (currentRoute == screenRoute) return true
    return navigationItems.any { it.route == screenRoute } &&
           currentRoute.startsWith("$screenRoute/")
}

private val RouteOwners: List<Pair<String, String>> = listOf(
    "search/" to "search_input",
    "genre/" to "search_input",
    "youtube_browse/" to "search_input",
    "browse/" to "search_input",
    "library/" to "library",
    "cipher_settings" to "settings",
    "playback_diagnostics" to "settings",
    "mochy_settings" to "settings",
    "general_settings" to "settings",
    "playback_settings" to "settings",
    "now_playing_settings" to "settings",
    "experimental_settings" to "settings",
    "developer_space" to "settings",
    "developer_playground" to "settings",
    "storage_settings" to "settings",
    "import_sync" to "settings",
    "import_providers" to "settings",
    "import_tunemymusic" to "settings",
    "import_progress" to "settings",
    "youtube_sync" to "settings",
    "account_import/" to "settings",
    "equalizer" to "settings",
)

private fun owningTabRoute(currentRoute: String?, navigationItems: List<Screens>): String? {
    if (currentRoute == null) return null
    navigationItems.firstOrNull { isRouteSelected(currentRoute, it.route, navigationItems) }
        ?.let { return it.route }
    RouteOwners.firstOrNull { (prefix, _) ->
        currentRoute == prefix || currentRoute.startsWith(prefix)
    }?.let { return it.second }

    // catch all so the route owners list doesn't have to stay exhaustive, every settings sub screen belongs to the settings tab, only a fallback since the back stack decides when it has a tab page in it
    if (currentRoute.endsWith("_settings") || currentRoute.startsWith("settings")) return "settings"
    return null
}

// the route this page was opened with, its arguments filled in, so album/{albumId} is the album that's on
@Suppress("DEPRECATION")
fun NavBackStackEntry.openedRoute(): String? =
    destination.route?.substringBefore('?')?.replace(RouteArgument) { arguments?.get(it.groupValues[1])?.toString().orEmpty() }

private val RouteArgument = Regex("\\{(\\w+)\\}")

// the tab the page on screen belongs to, the nearest tab page under it in the back stack, remembering the last tab from the route alone kept the wrong tab lit for pages no tab claims and reset to home wehn the bar left the screen
fun owningTab(backStack: List<NavBackStackEntry>, navigationItems: List<Screens>): String {
    val tabRoutes = navigationItems.mapTo(HashSet()) { it.route }
    backStack.asReversed().firstOrNull { it.destination.route in tabRoutes }
        ?.destination?.route
        ?.let { return it }
    // a stack without a tab page under it (a deep link): go by the route, else the first tab
    return owningTabRoute(backStack.lastOrNull()?.destination?.route, navigationItems)
        ?: navigationItems.firstOrNull()?.route.orEmpty()
}

// which tab each page belongs to kept by entry so a page that already left the stack can stil be placed, the tab slide reads this so an album open in the library slides like the library
class TabOwnership(private val navigationItems: List<Screens>) {
    private val tabRoutes = navigationItems.map { it.route }
    private val owners = HashMap<String, String>()

    fun update(backStack: List<NavBackStackEntry>) {
        var owner: String? = null
        backStack.forEach { entry ->
            val route = entry.destination.route
            if (route != null && route in tabRoutes) owner = route
            owner?.let { owners[entry.id] = it }
        }
        // saved tab stacks keep their entries' ids, so only trim when it has clearly grown stale
        if (owners.size > 400) {
            val live = backStack.mapTo(HashSet()) { it.id }
            owners.keys.retainAll(live)
        }
    }

    /** the tab's position in the bar, or -1 when nothing places it */
    fun indexOf(entry: NavBackStackEntry, backStack: List<NavBackStackEntry>): Int {
        update(backStack)
        val owner = owners[entry.id] ?: entry.destination.route?.takeIf { it in tabRoutes }
            ?: owningTabRoute(entry.destination.route, navigationItems)
        return tabRoutes.indexOf(owner)
    }
}

/** The bar itself, a stadium the mini player's 64dp matches. */
internal val NavBarHeight = 64.dp
internal val NavBarShape by squarable { RoundedCornerShape(50) }

/** How bright an unlit tab's icon and label are. */
private const val UnlitIconAlpha = 0.50f

/** Crisp dark halo behind labels so text stays legible over crystal-clear Liquid Glass. */
internal val ChromeTextLegibilityShadow = Shadow(
    color = Color.Black.copy(alpha = 0.48f),
    offset = Offset(0f, 1.5f),
    blurRadius = 5f,
)

@Composable
fun AppNavigationBar(
    navigationItems: List<Screens>,
    currentRoute: String?,
    /** from [owningTab]: the tab the page on screen belongs to */
    selectedTabRoute: String,
    onItemClick: (Screens, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    slimNav: Boolean = false,
    /** a second quick tap on Search: straight into typing */
    onSearchDoubleTap: (() -> Unit)? = null,
    /** "module/page" while one of a module's pages is on screen, so a look's bar can light its tab */
    currentPage: String? = null,
    /** opens a look's own tab page */
    onOpenRoute: (String) -> Unit = {},
    /** one page back, for a look's bar with a back button in it */
    onBack: () -> Unit = {},
    /** the player is over the app, so a look's moving bar can rest */
    obscured: () -> Boolean = { false },
    /** a look with a nav bar of its own draws it in this one's place */
    moduleBar: com.mochyy.mochymusic.modules.skin.ActiveBar? = com.mochyy.mochymusic.modules.skin.ActiveSkin.bar,
) {
    if (moduleBar != null) {
        ModuleNavBar(
            active = moduleBar,
            navigationItems = navigationItems,
            selectedTabRoute = selectedTabRoute,
            currentRoute = currentRoute,
            currentPage = currentPage,
            onItemClick = onItemClick,
            onOpenRoute = onOpenRoute,
            onBack = onBack,
            onSearchDoubleTap = onSearchDoubleTap,
            pureBlack = pureBlack,
            obscured = obscured,
            modifier = modifier,
        )
        return
    }
    val glassState = LocalGlassState.current ?: remember { GlassState() }
    val accentWash = rememberChromeAccentWash()
    val uiLook = LocalAppUiLook.current
    val selectedIndex = navigationItems.indexOfFirst { it.route == selectedTabRoute }
    val tabCount = navigationItems.size
    val pill = rememberNavPill(selectedIndex)
    // a look's glass can draw its own edge and its own pill, and then mochy leaves its hairline, shadow or highlight out
    val moduleGlass = rememberChromeModuleGlass()
    val dockLamp = rememberFingerLamp()
    val tabsLensGlass = moduleGlass?.takeIf { it.isNative && it.shader != null && it.onTabs && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU }
    val density = LocalDensity.current
    val glassPill = remember(pill, tabCount, density) {
        { bar: Size -> pill.forGlass(bar, with(density) { NavRowPadding.toPx() }, tabCount, density) }
    }
    val scrollCollapse = LocalChromeScrollCollapse.current
    val mergesMini = scrollCollapse?.mergesMini == true
    val miniFrame = LocalMiniPillFrame.current
    val compactFold: () -> Float = remember(scrollCollapse) { { scrollCollapse?.fold?.value ?: 0f } }
    val scrollSqueeze: () -> Float = remember(scrollCollapse) { { scrollCollapse?.squeeze ?: 0f } }
    val showLiveCapsuleRow by remember(mergesMini, scrollCollapse) {
        derivedStateOf { mergesMini && compactFold() > 0.001f }
    }
    val showFullDockPill by remember(mergesMini, scrollCollapse) {
        derivedStateOf { !mergesMini || compactFold() < 0.999f }
    }
    val liveGlassPill = remember(glassPill, mergesMini, scrollCollapse) {
        { bar: Size -> if (mergesMini && compactFold() > 0.01f) null else glassPill(bar) }
    }
    val (miniStyle) = rememberEnumPreference(MiniPlayerStyleKey, defaultValue = MiniPlayerStyle.COLOROS_CAPSULE)
    val (capsuleSize) = rememberEnumPreference(MiniCapsuleSizeKey, defaultValue = MiniCapsuleSize.MEDIUM)
    val (showSideArcsPref) = rememberPreference(MiniCapsuleSideArcsKey, defaultValue = true)
    val (glassLevel) = rememberEnumPreference(MiniCapsuleGlassKey, defaultValue = MiniCapsuleGlassLevel.BALANCED)
    val mw = com.mochyy.mochymusic.ui.utils.LocalMultiWindowMetrics.current
    val showSideArcs = showSideArcsPref && mw.showCapsuleSideArcs
    val collapsedOrbSize = if (mw.inMultiWindow) minOf(capsuleSize.orbDp.dp, mw.compactOrbMaxDp.dp) else capsuleSize.orbDp.dp
    val expandedBarHeight = if (mw.inMultiWindow) {
        maxOf(mw.navBarHeightDp.dp, collapsedOrbSize + 2.dp)
    } else {
        maxOf(if (slimNav) 60.dp else NavBarHeight, collapsedOrbSize + 4.dp)
    }
    val barVerticalPadding = if (mw.inMultiWindow && mw.isCompactHeight) 4.dp else 8.dp
    val barSidePadding = if (mw.inMultiWindow) mw.barSideInsetDp.dp else 12.dp
    val collapsedRowSidePadding = when (miniStyle.collapsedMode) {
        MiniCollapsedMode.EDGE_TO_EDGE_BAR -> 0.dp
        MiniCollapsedMode.FULL_WIDTH_BAR -> if (mw.inMultiWindow) mw.barSideInsetDp.dp else 8.dp
        MiniCollapsedMode.TWO_PIECE_WIDE -> if (mw.inMultiWindow) mw.barSideInsetDp.dp else 10.dp
        else -> barSidePadding
    }
    val hasCollapsedLeftOrb = miniStyle.collapsedMode == MiniCollapsedMode.THREE_PIECE_ORBS ||
        miniStyle.collapsedMode == MiniCollapsedMode.TWO_PIECE_WIDE
    val fullBarWidth = remember { IntArray(1) }
    val rowPaddingPx = with(density) { NavRowPadding.toPx() }
    val miniOrigin = with(density) {
        val originStart = if (miniFrame.merged) miniFrame.start else miniStyle.expandedSideInsetDp.dp
        val originEnd = if (miniFrame.merged) miniFrame.end else miniStyle.expandedSideInsetDp.dp
        ColorOs17MiniOrigin(
            left = (originStart - collapsedRowSidePadding).toPx(),
            right = (originEnd - collapsedRowSidePadding).toPx(),
            top = -(8.dp + miniFrame.height).toPx(),
            height = miniFrame.height.toPx(),
        )
    }

    Box(
        modifier = modifier.graphicsLayer {
            val bounce = com.mochyy.mochymusic.ui.utils.AppMotion.effectiveBounceIntensity
            val chrome = computeChromeOverscrollTransform(
                overscrollY = ChromeOverscrollBridge.verticalOffsetPx,
                maxOffsetPx = ChromeOverscrollBridge.maxOffsetPx,
                followFactor = 0.16f,
                intensity = bounce,
            )
            translationY = chrome.translationY
            scaleX = chrome.scaleX
            scaleY = chrome.scaleY
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(vertical = barVerticalPadding)
                .height(expandedBarHeight)
                .align(Alignment.TopCenter),
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (showFullDockPill) {
                val dockBrushState = rememberHolidayDockBrushState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = barSidePadding)
                        .layout { measurable, constraints ->
                            if (mergesMini) {
                                val c = compactFold().coerceIn(0f, 1f)
                                if (constraints.hasBoundedWidth && c <= 0.001f) {
                                    fullBarWidth[0] = constraints.maxWidth
                                }
                                if (hasCollapsedLeftOrb) {
                                    val e = c * c * (3f - 2f * c)
                                    val orbInsetPx = 2.dp.toPx()
                                    val orbPx = collapsedOrbSize.toPx()
                                    val w = (constraints.maxWidth + (orbPx - constraints.maxWidth) * e).roundToInt().coerceAtLeast(1)
                                    val h = (constraints.maxHeight + (orbPx - constraints.maxHeight) * e).roundToInt().coerceAtLeast(1)
                                    val placeable = measurable.measure(Constraints.fixed(w, h))
                                    val slotH = constraints.maxHeight.coerceAtLeast(h)
                                    layout(constraints.maxWidth, slotH) {
                                        placeable.place((orbInsetPx * e).roundToInt(), ((slotH - h) / 2f).roundToInt())
                                    }
                                } else {
                                    val placeable = measurable.measure(constraints)
                                    layout(placeable.width, placeable.height) {
                                        placeable.place(0, 0)
                                    }
                                }
                            } else {
                                val fold = compactFold().coerceIn(0f, 1.2f)
                                val sideInsetPx = lerp(0.dp, 16.dp, fold).roundToPx().coerceAtLeast(0)
                                val barH = lerp(expandedBarHeight, collapsedOrbSize, fold).roundToPx().coerceAtLeast(44.dp.roundToPx())
                                val maxW = (constraints.maxWidth - sideInsetPx * 2).coerceAtLeast(0)
                                val placeable = measurable.measure(Constraints.fixed(maxW, barH))
                                val slotH = constraints.maxHeight.coerceAtLeast(barH)
                                layout(constraints.maxWidth, slotH) {
                                    placeable.place(sideInsetPx, slotH - barH)
                                }
                            }
                        }
                        .graphicsLayer {
                            val c = compactFold().coerceIn(0f, 1f)
                            val squeeze = scrollSqueeze() * (1f - c)
                            val s = 1f - ChromeSqueezeAmount * squeeze
                            val kick = (scrollCollapse?.bounceKick?.value ?: 0f) * (1f - c)
                            val kickY = kick * 9.dp.toPx()
                            val kickScaleX = 1f - kick * 0.038f
                            val kickScaleY = 1f + kick * 0.052f
                            if (mergesMini && !hasCollapsedLeftOrb) {
                                val e = c * c * (3f - 2f * c)
                                alpha = (1f - e * 1.45f).coerceIn(0f, 1f)
                                translationY = 18.dp.toPx() * e + kickY
                                val shrink = 1f - 0.06f * e
                                scaleX = s * shrink * kickScaleX
                                scaleY = s * shrink * kickScaleY
                            } else {
                                translationY = kickY
                                scaleX = s * kickScaleX
                                scaleY = s * kickScaleY
                            }
                        }
                        .press3D(maxTilt = 3.5f, pressedScale = 0.95f)
                        .carriesLamp(dockLamp) { !mergesMini || compactFold() < 0.05f }
                        .then(if (moduleGlass?.shadow == false) Modifier else Modifier.dropShadow(NavBarShape, ChromeShadow))
                        .overlayEdge(NavBarShape, deepest = 6.dp, isTabBar = true)
                        .holidayTetRimFlora(
                            brushState = dockBrushState,
                            cornerDp = expandedBarHeight / 2,
                            obscured = { obscured() || (mergesMini && compactFold() > 0.55f) },
                            seed = 11,
                            alphaProvider = { if (mergesMini) (1f - compactFold() * 1.8f).coerceIn(0f, 1f) else 1f },
                        )
                        .clip(NavBarShape)
                        .holidayDockSwipeBrush(dockBrushState)
                        .drawWithContent {
                            drawContent()
                            val cornerPx = LookShapes.pill(size.height)
                            if (moduleGlass?.outline != false) drawChromeOutline(Offset.Zero, size, cornerRadius = cornerPx)
                            if (com.mochyy.mochymusic.ui.utils.AppMotion.enabled) {
                                val dragState = computeDockDragThresholdGlow(
                                    rawTabPos = pill.dragRawPos,
                                    tabCount = tabCount,
                                    dragGlow = pill.dragGlow.value,
                                    thresholdPulse = pill.thresholdPulse.value,
                                )
                                val scrollState = computeDockScrollThresholdGlow(
                                    squeeze = scrollSqueeze() * (1f - compactFold().coerceIn(0f, 1f)),
                                    overscrollY = ChromeOverscrollBridge.verticalOffsetPx,
                                    maxOverscrollPx = ChromeOverscrollBridge.maxOffsetPx,
                                )
                                val glow = mergeDockGlows(dragState, scrollState)
                                if (glow.intensity > 0.004f) {
                                    drawDockThresholdGlow(
                                        state = glow,
                                        glowColor = resolveDockGlowColor(uiLook, accentWash),
                                        cornerRadius = cornerPx,
                                    )
                                }
                            }
                        }
                ) {
                    FrostedChromeGlass(
                        state = glassState,
                        pureBlack = pureBlack,
                        accentWash = accentWash,
                        modifier = Modifier.fillMaxSize(),
                        pill = liveGlassPill,
                        // Stop replaying/blurring the full-width dock glass once collapsed into the live capsule row
                        obscured = {
                            obscured() ||
                                (mergesMini && !hasCollapsedLeftOrb && compactFold() >= 0.72f) ||
                                (mergesMini && hasCollapsedLeftOrb && compactFold() >= 0.999f)
                        },
                    )
                    if (dockLamp != null) {
                        Spacer(Modifier.fillMaxSize().litBy(dockLamp))
                    }

                    Row(
                        modifier = Modifier
                            .then(
                                if (tabsLensGlass != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    Modifier.throughGlass(tabsLensGlass, liveGlassPill, Color.White)
                                } else Modifier
                            )
                            .then(
                                if (mergesMini) {
                                    Modifier.keepBuiltInTabsCentered(
                                        fold = compactFold,
                                        fullWidth = fullBarWidth,
                                        litIndex = selectedIndex,
                                        tabCount = tabCount,
                                        rowPaddingPx = rowPaddingPx,
                                    )
                                } else Modifier
                            )
                            .fillMaxSize()
                            .padding(horizontal = NavRowPadding)
                            .navHighlight(pill, tabCount) { moduleGlass?.drawsPill != true && !(mergesMini && compactFold() > 0.01f) }
                            .navPillDrag(pill, tabCount, selectedIndex) { index ->
                                navigationItems.getOrNull(index)?.let { onItemClick(it, index == selectedIndex) }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        navigationItems.forEachIndexed { index, screen ->
                            // lit is the tab this page belongs to, what a tap on it does is the caller's call
                            NavTab(
                                screen = screen,
                                isSelected = screen.route == selectedTabRoute,
                                onItemClick = onItemClick,
                                onDoubleTap = onSearchDoubleTap.takeIf { screen == Screens.Search },
                                hoverWeight = { pill.hoverOver(index) },
                                compactFold = compactFold,
                                unselectedFade = { if (mergesMini) (1f - compactFold() * 2.8f).coerceIn(0f, 1f) else 1f },
                                hideLabel = mw.hideNavLabels,
                            )
                        }
                    }

                    com.mochyy.mochymusic.ui.holiday.HolidayDockOverlay(
                        brushState = dockBrushState,
                        obscured = { obscured() || (mergesMini && compactFold() > 0.55f) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (showLiveCapsuleRow) {
                val activeScreen = navigationItems.getOrNull(selectedIndex) ?: navigationItems.firstOrNull()
                val rightOrbScreen = navigationItems.firstOrNull { it == Screens.Search }
                    ?.takeIf { selectedTabRoute != Screens.Search.route }
                    ?: navigationItems.firstOrNull { it != activeScreen }
                ColorOs17CollapsedLiveRow(
                    fold = compactFold,
                    rowHeight = expandedBarHeight,
                    orbSize = collapsedOrbSize,
                    miniStyle = miniStyle,
                    capsuleSize = capsuleSize,
                    showSideArcs = showSideArcs,
                    glassLevel = glassLevel,
                    barSidePadding = collapsedRowSidePadding,
                    miniOrigin = miniOrigin,
                    activeScreen = activeScreen,
                    rightOrbScreen = rightOrbScreen,
                    glassState = glassState,
                    accentWash = accentWash,
                    pureBlack = pureBlack,
                    obscured = obscured,
                    onExpand = { scrollCollapse?.expand() },
                    onRightOrbTap = { screen -> onItemClick(screen, false) },
                    onSearchDoubleTap = onSearchDoubleTap,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = collapsedRowSidePadding),
                )
            }
        }
    }
}

// a tab's tap, or with a double tap handler a second tap close behind the first, the first still goes to the tab at once and the second runs the double tap handler instead
internal fun tabTapped(
    lastTap: LongArray,
    doubleTapTimeoutMillis: Long,
    onDoubleTap: (() -> Unit)?,
    haptics: MochyHaptics? = null,
    onTap: () -> Unit,
) {
    val now = android.os.SystemClock.uptimeMillis()
    if (onDoubleTap != null && now - lastTap[0] < doubleTapTimeoutMillis) {
        lastTap[0] = 0L
        haptics?.play(HapticCue.CONFIRM)
        onDoubleTap()
    } else {
        lastTap[0] = now
        haptics?.play(HapticCue.TAP)
        onTap()
    }
}

// one tab of the bar, its icon and compact label brighten as it lights up or as the dragged pill passes over it
@Composable
internal fun RowScope.NavTab(
    screen: Screens,
    isSelected: Boolean,
    onItemClick: (Screens, Boolean) -> Unit,
    onDoubleTap: (() -> Unit)?,
    hoverWeight: () -> Float = { 0f },
    compactFold: () -> Float = { 0f },
    unselectedFade: () -> Float = { 1f },
    hideLabel: Boolean = false,
) {
    val viewConfiguration = LocalViewConfiguration.current
    val haptics = LocalMochyHaptics.current
    val uiLook = LocalAppUiLook.current
    val activeTint = if (uiLook == AppUiLook.MOCHY) Color.White else uiLook.accentColor()
    val interactionSource = remember { MutableInteractionSource() }
    val lastTap = remember { longArrayOf(0L) }
    val lit = animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = MotionGroup.TABS.tween(200),
        label = "nav_tab_lit"
    )
    val selectPop = remember { androidx.compose.animation.core.Animatable(1f) }
    val wasSelected = remember { booleanArrayOf(isSelected) }
    androidx.compose.runtime.LaunchedEffect(isSelected) {
        val prev = wasSelected[0]
        wasSelected[0] = isSelected
        if (isSelected && !prev) {
            val bounce = com.mochyy.mochymusic.ui.utils.AppMotion.effectiveBounceIntensity
            if (bounce != com.mochyy.mochymusic.constants.BounceIntensity.OFF) {
                val peak = 1f + 0.14f * bounce.pressDepthMultiplier.coerceIn(0.6f, 1.4f)
                selectPop.animateTo(peak, tween(85))
                selectPop.animateTo(
                    1f,
                    androidx.compose.animation.core.spring(
                        dampingRatio = bounce.pressReleaseDamping.coerceIn(0.40f, 0.85f),
                        stiffness = bounce.pressReleaseStiffness,
                    ),
                )
            }
        }
    }

    // Both icons stay loaded, so lighting a tab never shows an empty frame while its filled icon loads.
    val unlitIcon = coil3.compose.rememberAsyncImagePainter(model = screen.iconIdInactive)
    val litIcon = coil3.compose.rememberAsyncImagePainter(model = screen.iconIdActive)
    val iconSize = 20.dp
    val effectiveLit = { maxOf(lit.value, hoverWeight()).coerceIn(0f, 1f) }

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer {
                alpha = if (isSelected) 1f else unselectedFade()
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .pressBounce(interactionSource, pressedScale = 0.88f)
            .clickable(
                interactionSource = interactionSource,
                indication = RemoteFocus,
                onClick = {
                    tabTapped(lastTap, viewConfiguration.doubleTapTimeoutMillis, onDoubleTap, haptics) {
                        onItemClick(screen, isSelected)
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    val s = (1f + 0.10f * compactFold().coerceIn(0f, 1f)) * selectPop.value
                    scaleX = s
                    scaleY = s
                },
            ) {
                if (screen == Screens.Library) {
                    LibraryDownloadIcon { TabIcons(screen, unlitIcon, litIcon, iconSize, effectiveLit, activeTint) }
                } else {
                    TabIcons(screen, unlitIcon, litIcon, iconSize, effectiveLit, activeTint)
                }
            }
            if (!hideLabel) Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val lp = (1f - compactFold() * 1.6f).coerceIn(0f, 1f)
                        val placeable = measurable.measure(constraints)
                        val h = (placeable.height * lp).toInt()
                        layout(placeable.width, h) {
                            placeable.place(0, 0)
                        }
                    }
                    .graphicsLayer {
                        val lp = (1f - compactFold() * 1.6f).coerceIn(0f, 1f)
                        alpha = lp
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            ) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(screen.navLabelId),
                    color = if (isSelected) activeTint else Color.White,
                    fontSize = 10.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    style = TextStyle(shadow = ChromeTextLegibilityShadow),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        alpha = UnlitIconAlpha + (1f - UnlitIconAlpha) * effectiveLit()
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                )
            }
        }
    }
}

/** a tab's two icons, the filled one fading in over the outline as the tab lights up */
@Composable
private fun TabIcons(
    screen: Screens,
    unlitIcon: androidx.compose.ui.graphics.painter.Painter,
    litIcon: androidx.compose.ui.graphics.painter.Painter,
    iconSize: androidx.compose.ui.unit.Dp,
    lit: () -> Float,
    activeTint: Color = Color.White,
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            painter = unlitIcon,
            contentDescription = stringResource(screen.titleId),
            tint = Color.White,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val active = lit()
                    alpha = (UnlitIconAlpha + (1f - UnlitIconAlpha) * active) * (1f - active)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
        )
        Icon(
            painter = litIcon,
            contentDescription = null,
            tint = activeTint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    alpha = lit()
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
        )
    }
}
