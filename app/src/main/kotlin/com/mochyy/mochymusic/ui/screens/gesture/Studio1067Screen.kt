// Studio1067Screen.kt
// Dedicated Customisation menu gathering Mochy 10.6.7 visual/motion controls and 1-tap Pearmochy & Deep Mix add-ons.

package com.mochyy.mochymusic.ui.screens.gesture

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AppRoundingKey
import com.mochyy.mochymusic.constants.CrossmixEngineKey
import com.mochyy.mochymusic.constants.DefaultPlayerCoverStyle
import com.mochyy.mochymusic.constants.FullCoverMode
import com.mochyy.mochymusic.constants.FullCoverModeKey
import com.mochyy.mochymusic.constants.PlayerCoverStyle
import com.mochyy.mochymusic.constants.PlayerCoverStyleKey
import com.mochyy.mochymusic.constants.ThumbnailCornerRadiusKey
import com.mochyy.mochymusic.modules.ModuleRegistry
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.HomeCardCornerRadius
import com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState
import com.mochyy.mochymusic.ui.component.LocalSettingsScroll
import com.mochyy.mochymusic.ui.component.SettingsScroll
import com.mochyy.mochymusic.ui.screens.audiolab.LabBackButton
import com.mochyy.mochymusic.ui.screens.audiolab.LabCard
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.settings.customVi
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.ModulesViewModel
import kotlinx.coroutines.launch

const val Studio1067Route = "customisation_1067"

private const val PearmochyReleaseUrl = "https://github.com/realidkroo/pearmochy/releases"
private const val DeepMixReleaseUrl = "https://github.com/realidkroo/mochy-deepmix/releases/tag/v1.0.0"
private const val DeepMixPackId = "com.mochyy.pack.deepmix"
private const val DeepMixEngineId = "deepmix"

/** Entry banner placed at the top of Customisation for 1-tap access to the dedicated 10.6.7 Studio menu. */
@Composable
internal fun Studio1067BannerCard(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vi = customVi()
    val cardShape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1D283A),
                        Color(0xFF171822),
                        Color(0xFF1C1C20),
                    ),
                ),
            )
            .border(1.dp, Color(0xFF56A8FF).copy(alpha = 0.34f), cardShape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF2F8FFF).copy(alpha = 0.20f))
                    .border(1.dp, Color(0xFF6BB5FF).copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.sparks),
                    contentDescription = null,
                    tint = Color(0xFF8EC5FF),
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(R.string.settings_studio_1067_category),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (vi) {
                        "Pearmochy 2.3.2, Deep Mix 1.0, đường cong động, bo góc, bìa tràn viền & kính mờ mới"
                    } else {
                        "Pearmochy 2.3.2, Deep Mix 1.0, motion curves, rounding, full cover & live blur"
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Studio1067Screen(
    navController: NavController,
    modulesViewModel: ModulesViewModel = hiltViewModel(),
) {
    val vi = customVi()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val direction = LocalLayoutDirection.current
    val sideInsets = WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.displayCutout).asPaddingValues()
    val startInset = sideInsets.calculateStartPadding(direction)
    val endInset = sideInsets.calculateEndPadding(direction)
    val listState = rememberLazyListState()
    val settingsScroll = remember(listState, statusTop) {
        SettingsScroll(state = null, clearTop = statusTop + 16.dp, lazyState = listState)
    }

    val moduleEntries by modulesViewModel.entries.collectAsState()
    val installedPacks by modulesViewModel.installedPacks.collectAsState()
    val pearmochyEntry = remember(moduleEntries) {
        moduleEntries.firstOrNull {
            it.id.equals("cupertino", ignoreCase = true) ||
                it.module.info.name.contains("pearmochy", ignoreCase = true)
        }
    }
    val deepMixPack = remember(installedPacks) {
        installedPacks.firstOrNull {
            it.packId.equals(DeepMixPackId, ignoreCase = true) ||
                it.providerIds.any { pid -> pid.equals(DeepMixEngineId, ignoreCase = true) }
        }
    }
    val deepMixEntry = remember(moduleEntries) {
        moduleEntries.firstOrNull { it.id.equals(DeepMixEngineId, ignoreCase = true) }
    }
    val hasDeepMix = deepMixPack != null || deepMixEntry != null

    var installingPearmochy by remember { mutableStateOf(false) }
    var installingDeepMix by remember { mutableStateOf(false) }
    var pearmochyStatus by remember { mutableStateOf<String?>(null) }
    var deepMixStatus by remember { mutableStateOf<String?>(null) }

    val (crossmixEngine, setCrossmixEngine) = rememberPreference(CrossmixEngineKey, defaultValue = "")
    val (coverRadiusPx, setCoverRadius) = rememberPreference(ThumbnailCornerRadiusKey, defaultValue = DefaultCoverRadius)
    val (_, setAppRounding) = rememberPreference(AppRoundingKey, defaultValue = DefaultCoverRadius)
    val (coverStyle, setCoverStyle) = rememberEnumPreference(PlayerCoverStyleKey, defaultValue = DefaultPlayerCoverStyle)
    val (fullCoverMode, setFullCoverMode) = rememberEnumPreference(FullCoverModeKey, defaultValue = FullCoverMode.ALWAYS_FULL)

    val playerConnection = LocalPlayerConnection.current
    val playerSheetState = LocalPlayerBottomSheetState.current
    val playFirstMsg = stringResource(R.string.customise_play_first)
    val openCurves = remember(navController) { { navController.navigate(MotionCurvesRoute) } }

    CompositionLocalProvider(LocalSettingsScroll provides settingsScroll) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = startInset + CustomisePageMargin,
                    end = endInset + CustomisePageMargin,
                    top = statusTop + 18.dp,
                    bottom = bottomInset + 36.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
            ) {
                item(key = "studio1067_header") {
                    Column(Modifier.fillMaxWidth()) {
                        LabBackButton(onBack = { navController.navigateUp() })
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.settings_studio_1067_category),
                            style = PageTitleStyle,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (vi) {
                                "Menu tùy biến riêng tập hợp toàn bộ nâng cấp Mochy 10.6.7, giao diện kính lỏng Pearmochy 2.3.2 và bộ trộn Deep Mix 1.0."
                            } else {
                                "Dedicated customisation hub for Mochy 10.6.7 motion, cover & blur upgrades plus Pearmochy 2.3.2 and Deep Mix 1.0."
                            },
                            fontFamily = InterFontFamily,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            color = Color.White.copy(alpha = 0.62f),
                        )
                    }
                }

                // ---- 1. Official 10.6.7 Modules (Pearmochy 2.3.2 & Deep Mix 1.0.0) ----
                item(key = "studio1067_modules") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StudioGroupHeader(
                            title = if (vi) "Gói mở rộng chính thức 10.6.7" else "Official 10.6.7 add-ons",
                            subtitle = if (vi) "Cài trực tiếp từ GitHub Releases chính chủ realidkroo chỉ với 1 chạm" else "1-tap install directly from official realidkroo GitHub Releases",
                        )

                        // Pearmochy 2.3.2 Liquid Glass Look Module
                        AddonModuleCard(
                            title = "Pearmochy",
                            badge = pearmochyEntry?.let { "v${it.module.info.version}" } ?: "v2.3.2 · ~360 KB",
                            accent = Color(0xFF2F8FFF),
                            iconRes = R.drawable.sparks,
                            description = if (vi) {
                                "Giao diện Liquid Glass toàn diện: thanh tab kính lỏng, menu giọt kính, trình phát tràn viền & màn hình khoá Pearmochy."
                            } else {
                                "Full Liquid Glass look: glass tab bar, drop-of-glass menus, translucent player & Pearmochy lock screen."
                            },
                            statusText = pearmochyStatus,
                            busy = installingPearmochy,
                            installed = pearmochyEntry != null,
                            enabled = pearmochyEntry?.enabled == true,
                            onToggle = { on ->
                                pearmochyEntry?.let { modulesViewModel.setEnabled(it.id, on) }
                            },
                            primaryLabel = if (pearmochyEntry != null) {
                                if (vi) "Tuỳ chỉnh Pearmochy" else "Configure Pearmochy"
                            } else {
                                if (vi) "Cài & Bật Pearmochy" else "Install & Enable Pearmochy"
                            },
                            onPrimaryClick = {
                                if (pearmochyEntry != null) {
                                    navController.navigate("module/${pearmochyEntry.id}")
                                } else if (!installingPearmochy) {
                                    installingPearmochy = true
                                    pearmochyStatus = if (vi) "Đang tải Pearmochy từ GitHub…" else "Downloading Pearmochy from GitHub…"
                                    scope.launch {
                                        val result = runCatching { modulesViewModel.check(PearmochyReleaseUrl) }.getOrNull()
                                        when (result) {
                                            is ModuleRegistry.LinkCheck.Ready -> {
                                                val installedId = modulesViewModel.install(result)
                                                if (installedId != null) {
                                                    modulesViewModel.setEnabled(installedId, true)
                                                    pearmochyStatus = if (vi) "Đã cài & bật Pearmochy!" else "Installed & enabled Pearmochy!"
                                                    Toast.makeText(context, pearmochyStatus, Toast.LENGTH_SHORT).show()
                                                } else {
                                                    pearmochyStatus = if (vi) "Không thể khởi chạy gói Pearmochy." else "Couldn't activate Pearmochy."
                                                }
                                            }
                                            else -> {
                                                pearmochyStatus = linkCheckErrorMessage(result, vi)
                                            }
                                        }
                                        installingPearmochy = false
                                    }
                                }
                            },
                            secondaryLabel = if (pearmochyEntry != null) {
                                if (vi) "Kiểm tra bản mới" else "Check updates"
                            } else null,
                            onSecondaryClick = if (pearmochyEntry != null) {
                                {
                                    pearmochyStatus = if (vi) "Đang kiểm tra cập nhật…" else "Checking updates…"
                                    modulesViewModel.checkUpdate(pearmochyEntry.id)
                                }
                            } else null,
                        )

                        // Deep Mix 1.0.0 Crossmix Engine Pack
                        val deepMixSelected = crossmixEngine.equals(DeepMixEngineId, ignoreCase = true)
                        AddonModuleCard(
                            title = "Deep Mix",
                            badge = deepMixPack?.let { "v${it.version}" } ?: "v1.0.0 · ~21 MB",
                            accent = Color(0xFF34D399),
                            iconRes = R.drawable.ic_mix_it,
                            description = if (vi) {
                                "Engine Crossmix nâng cao dùng mô hình lớn nhận diện beat, ô nhịp & giọng hát chính xác hơn khi chuyển bài."
                            } else {
                                "Bigger Crossmix engine with larger beat, bar & vocal models for tighter transitions."
                            },
                            statusText = deepMixStatus ?: if (hasDeepMix) {
                                if (deepMixSelected) {
                                    if (vi) "Đang dùng Deep Mix làm Engine Crossmix" else "Active as Crossmix Engine"
                                } else {
                                    if (vi) "Đã cài — bật công tắc để chọn làm Engine Crossmix" else "Installed — toggle switch to select as Crossmix Engine"
                                }
                            } else null,
                            busy = installingDeepMix,
                            installed = hasDeepMix,
                            enabled = deepMixSelected,
                            onToggle = { on ->
                                if (on) {
                                    deepMixPack?.let { modulesViewModel.setPackEnabled(it.packId, true) }
                                    deepMixEntry?.let { modulesViewModel.setEnabled(it.id, true) }
                                    setCrossmixEngine(DeepMixEngineId)
                                } else {
                                    setCrossmixEngine("")
                                }
                            },
                            primaryLabel = if (hasDeepMix) {
                                if (vi) "Mở cài đặt Crossmix" else "Open Crossmix settings"
                            } else {
                                if (vi) "Cài & Dùng Deep Mix" else "Install & Use Deep Mix"
                            },
                            onPrimaryClick = {
                                if (hasDeepMix) {
                                    navController.navigate("crossmix_settings")
                                } else if (!installingDeepMix) {
                                    installingDeepMix = true
                                    deepMixStatus = if (vi) "Đang tải Deep Mix (~21 MB) từ GitHub…" else "Downloading Deep Mix (~21 MB) from GitHub…"
                                    scope.launch {
                                        val result = runCatching { modulesViewModel.check(DeepMixReleaseUrl) }.getOrNull()
                                        when (result) {
                                            is ModuleRegistry.LinkCheck.ReadyPack -> {
                                                val added = modulesViewModel.installPack(
                                                    result.prepared,
                                                    result.prepared.index.modules,
                                                )
                                                if (added != null) {
                                                    setCrossmixEngine(DeepMixEngineId)
                                                    deepMixStatus = if (vi) "Đã cài & chọn Deep Mix làm Engine Crossmix!" else "Installed & selected Deep Mix as Crossmix Engine!"
                                                    Toast.makeText(context, deepMixStatus, Toast.LENGTH_SHORT).show()
                                                } else {
                                                    deepMixStatus = if (vi) "Cài gói Deep Mix thất bại." else "Deep Mix pack installation failed."
                                                }
                                            }
                                            is ModuleRegistry.LinkCheck.InvalidPack -> {
                                                deepMixStatus = result.reason
                                            }
                                            else -> {
                                                deepMixStatus = linkCheckErrorMessage(result, vi)
                                            }
                                        }
                                        installingDeepMix = false
                                    }
                                }
                            },
                            secondaryLabel = if (!hasDeepMix) {
                                if (vi) "Mở Crossmix" else "Crossmix"
                            } else null,
                            onSecondaryClick = if (!hasDeepMix) {
                                { navController.navigate("crossmix_settings") }
                            } else null,
                        )
                    }
                }

                item(key = "studio1067_div1") { StudioDivider() }

                // ---- 2. Full Edge-to-Edge Cover Mode (10.6.7) ----
                item(key = "studio1067_cover") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StudioGroupHeader(
                            title = if (vi) "Bìa tràn viền 10.6.7" else "Full edge-to-edge cover",
                            subtitle = if (vi) "Chế độ thích ứng ảnh động (Adaptive) hoặc luôn tràn viền kèm tay kéo chỉnh khung ảnh" else "Adaptive animated cover mode or always full edge-to-edge with drag handle",
                        )
                        LabCard(padding = 18.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                        Text(
                                            text = if (vi) "Dùng bìa tràn viền (Edge to edge)" else "Use Full edge-to-edge cover",
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            color = Color.White,
                                        )
                                        Text(
                                            text = if (vi) "Bật để dùng chế độ Adaptive / Always full và tay kéo dọc" else "Required for Adaptive / Always full mode & vertical drag handle",
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = Color.White.copy(alpha = 0.56f),
                                        )
                                    }
                                    AppSwitch(
                                        checked = coverStyle == PlayerCoverStyle.EDGE_TO_EDGE,
                                        onCheckedChange = { on ->
                                            setCoverStyle(if (on) PlayerCoverStyle.EDGE_TO_EDGE else PlayerCoverStyle.SQUARED)
                                        },
                                    )
                                }

                                MiniSegmented(
                                    options = listOf(
                                        stringResource(R.string.ps_cover_mode_adaptive),
                                        stringResource(R.string.ps_cover_mode_full),
                                    ),
                                    selectedIndex = if (fullCoverMode == FullCoverMode.ADAPTIVE) 0 else 1,
                                    onSelect = { idx ->
                                        setFullCoverMode(if (idx == 0) FullCoverMode.ADAPTIVE else FullCoverMode.ALWAYS_FULL)
                                        if (coverStyle != PlayerCoverStyle.EDGE_TO_EDGE) {
                                            setCoverStyle(PlayerCoverStyle.EDGE_TO_EDGE)
                                        }
                                    },
                                    enabled = true,
                                    height = 36.dp,
                                    track = Color.White.copy(alpha = 0.08f),
                                )

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .clickable {
                                            val hasMedia = playerConnection?.player?.currentMediaItem != null
                                            if (hasMedia) {
                                                playerSheetState?.expandSoft()
                                                playerConnection?.requestPlayerStudio()
                                            } else {
                                                Toast.makeText(context, playFirstMsg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        .padding(vertical = 12.dp),
                                ) {
                                    Text(
                                        text = if (vi) "Mở trình chỉnh bìa & tay kéo dọc" else "Open Cover Studio & drag handle",
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "studio1067_div2") { StudioDivider() }

                // ---- 3. Global Rounded Corners (0px - 45px) ----
                item(key = "studio1067_rounding") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StudioGroupHeader(
                            title = if (vi) "Bo góc toàn giao diện" else "Global rounded corners",
                            subtitle = if (vi) "Đồng bộ độ bo góc 0px–45px cho bìa nhạc, thẻ, thanh tìm kiếm, menu & nút bấm" else "0px–45px corner radius applied across covers, cards, sheets, bars & buttons",
                        )
                        CoverRoundingSection(
                            radiusPx = coverRadiusPx,
                            onRadiusChange = { next ->
                                setCoverRadius(next)
                                setAppRounding(next)
                                HomeCardCornerRadius = next.dp
                            },
                        )
                    }
                }

                item(key = "studio1067_div3") { StudioDivider() }

                // ---- 4. Motion Curves, Page Swipe & Spring Bounce ----
                item(key = "studio1067_motion") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        StudioGroupHeader(
                            title = if (vi) "Đường cong động & Hiệu ứng nảy" else "Motion curves & spring physics",
                            subtitle = if (vi) "Biểu đồ Spring/Curve từng khu vực, vuốt đóng trang theo ngón tay & độ nảy lò xo" else "Per-surface Spring/Curve graph, finger-following page close & elastic bounce",
                        )
                        AnimationSection(onOpenCurves = openCurves)
                        PageSwipeSection()
                        EdgeBounceSection()
                        BounceSection()
                    }
                }

                item(key = "studio1067_div4") { StudioDivider() }

                // ---- 5. Medium Blur & Live Blur ----
                item(key = "studio1067_blur") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        StudioGroupHeader(
                            title = if (vi) "Kính mờ & Live Blur 10.6.7" else "Blur & live frosted glass",
                            subtitle = if (vi) "Thêm mức làm mờ Trung bình (Medium), Live Blur sau cụm nút phát & làm mờ thành phần" else "Medium blur tier, live blur behind player controls & element blur",
                        )
                        BlurSection()
                        ElementBlurSection()
                    }
                }

                item(key = "studio1067_div5") { StudioDivider() }

                // ---- 6. Song Swipe Actions (Full Swipe & Second Button) ----
                item(key = "studio1067_swipes") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        StudioGroupHeader(
                            title = if (vi) "Cử chỉ vuốt bài hát 10.6.7" else "Song swipe actions",
                            subtitle = if (vi) "Hỗ trợ vuốt hết cỡ (Full swipe) và nút phụ thứ hai trên từng bài hát" else "Configure full swipe and second action button on track rows",
                        )
                        SwipeRightCard()
                        SwipeLeftCard()
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioGroupHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            color = Color.White,
        )
        Text(
            text = subtitle,
            fontFamily = InterFontFamily,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = Color.White.copy(alpha = 0.56f),
        )
    }
}

@Composable
private fun StudioDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.08f),
        thickness = 1.dp,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun AddonModuleCard(
    title: String,
    badge: String,
    accent: Color,
    iconRes: Int,
    description: String,
    statusText: String?,
    busy: Boolean,
    installed: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LabColors.Card)
            .border(1.dp, if (installed && enabled) accent.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.08f), shape)
            .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(accent.copy(alpha = 0.16f)),
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = title,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color.White,
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.18f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = badge,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = accent,
                            )
                        }
                    }
                    Text(
                        text = description,
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                if (installed) {
                    AppSwitch(checked = enabled, onCheckedChange = onToggle)
                }
            }

            if (!statusText.isNullOrBlank()) {
                Text(
                    text = statusText,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = accent.copy(alpha = 0.92f),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (installed) Color.White.copy(alpha = 0.12f) else accent)
                        .clickable(enabled = !busy, onClick = onPrimaryClick)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(if (installed) R.drawable.tune else R.drawable.download),
                                contentDescription = null,
                                tint = if (installed) Color.White else Color.Black,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = primaryLabel,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = if (installed) Color.White else Color.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (!secondaryLabel.isNullOrBlank() && onSecondaryClick != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(enabled = !busy, onClick = onSecondaryClick)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                    ) {
                        Text(
                            text = secondaryLabel,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun linkCheckErrorMessage(result: ModuleRegistry.LinkCheck?, vi: Boolean): String = when (result) {
    ModuleRegistry.LinkCheck.Unreachable, null -> if (vi) "Không kết nối được tới GitHub. Kiểm tra mạng rồi thử lại." else "Couldn't reach GitHub. Check your connection and try again."
    ModuleRegistry.LinkCheck.NoRelease -> if (vi) "Không tìm thấy bản phát hành trên GitHub." else "No release found on GitHub."
    ModuleRegistry.LinkCheck.NoModuleInRelease -> if (vi) "Bản phát hành không chứa tệp module hợp lệ." else "Release has no compatible module package."
    is ModuleRegistry.LinkCheck.InvalidPack -> result.reason
    is ModuleRegistry.LinkCheck.NotSigned -> if (vi) "Gói chưa được ký hợp lệ." else "Package signature check failed."
    else -> if (vi) "Không thể cài gói lúc này ($result)." else "Couldn't install package ($result)."
}
