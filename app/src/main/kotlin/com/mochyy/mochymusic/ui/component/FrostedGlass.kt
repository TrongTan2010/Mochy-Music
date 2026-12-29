// FrostedGlass.kt

package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.ChromeGlassStyle
import com.mochyy.mochymusic.constants.ChromeGlassStyleKey
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

// the floating chrome, the nav bar and the mini player, drawn to the figma with 131313 at 78% over the blurred app, a 2px white hairline at 5% just inside the edge and a faint shadow under it, both bars use what's here so they can't drift apart

/** How much of the chrome colour covers the blurred app. */
private const val FrostTintAlpha = 0.78f

/** The hairline is 2 real pixels on every screen, not 2dp: any thicker and it reads as a border. */
private const val ChromeOutlineWidthPx = 2f
private val ChromeOutlineColor = Color.White.copy(alpha = 0.05f)
private val ChromeOutlineStroke = Stroke(ChromeOutlineWidthPx)

/** Blur radius for the static/non-AGSL fallback chrome glass so it still reads as crystal liquid glass. */
private const val CrystalFallbackBlurRadius = 22f

/** Lifts the chrome off a light page without looking like a dark halo on a black one. */
val ChromeShadow = Shadow(
    radius = 22.dp,
    color = Color.Black.copy(alpha = 0.42f),
    spread = 1.dp,
    offset = androidx.compose.ui.unit.DpOffset(0.dp, 8.dp),
)

/** The lit tab's pill in the nav bar, and the round press behind the mini player's buttons. */
val ChromeHighlightColor: Color get() = if (LookTheme.pureOutline || LookTheme.noGrey) Color.Transparent else Color.White.copy(alpha = 0.1f)

// a faint grain over the glass, a dark blur only has a few shades to work with so without it the glass shows bands, this breaks them up and is too faint to see as grain
private const val FrostGrainAlpha = 0.035f
private const val FrostGrainTileSize = 64

/** A small tile of grain, half lighter and half darker pixels, repeated over the glass. Made once. */
private val FrostGrainBrush: ShaderBrush by lazy {
    val random = java.util.Random(0x6A55)
    val pixels = IntArray(FrostGrainTileSize * FrostGrainTileSize) {
        val alpha = random.nextInt(256) shl 24
        if (random.nextBoolean()) alpha or 0xFFFFFF else alpha
    }
    val tile = android.graphics.Bitmap.createBitmap(
        pixels, FrostGrainTileSize, FrostGrainTileSize, android.graphics.Bitmap.Config.ARGB_8888,
    )
    ShaderBrush(ImageShader(tile.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

// the frosted glass behind the nav bar and the mini player, the blur reads a margin of the app around the glass becuase it used to repeat the edge row and smear anything bright touching an edge across the whole bar, the parent has to clip it to its shape
@Composable
fun FrostedChromeGlass(
    state: GlassState,
    pureBlack: Boolean,
    accentWash: (() -> Color)?,
    modifier: Modifier = Modifier,
    // which bar this is, so a look's glass shader can draw each one its own way
    surface: ChromeSurface = ChromeSurface.NavBar,
    // the lit tab's pill for a glass that draws it, given the bar's size; read while drawing
    pill: ((Size) -> ChromePill?)? = null,
    // enables live gpu fallback blur on android 10-11 whenever blur is on
    fallbackBlur: Boolean = true,
    // lets chrome bars outside LocalAppContentObscured pause fallback captures behind the open player
    obscured: (() -> Boolean)? = null,
    // the corner in px for a look's glass on a shape that isn't a bar any more, below 0 for round ends
    corner: (() -> Float)? = null,
) {
    if (LookTheme.noBlur) {
        Box(modifier = modifier.fillMaxSize().background(LookTheme.cardFill(Color.Black)))
        return
    }
    val moduleGlass = rememberChromeModuleGlass()
    // if the captured backdrop was discarded, keep mochy's own frosted chrome until a fresh capture lands
    if (moduleGlass != null) {
        if (moduleGlass.isNative && moduleGlass.shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (state.hasBackdropContent) {
                ModuleChromeGlass(state, moduleGlass, pureBlack, accentWash, surface, modifier, pill, obscured, corner = corner)
                return
            }
        } else {
            val transpiled = moduleGlass.shader as? TranspiledAgsl
            var showStaticFallback = true
            if (!moduleGlass.isNative && transpiled != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var glFailed by remember(moduleGlass) { mutableStateOf(false) }
                if (!glFailed) {
                    showStaticFallback = false
                    // mount directly on api 29-30 so FallbackModuleChromeGlass registers its own fallback reader instead of thrashing through GlassPillBackground first
                    FallbackModuleChromeGlass(
                        state = state,
                        glass = moduleGlass,
                        transpiled = transpiled,
                        pureBlack = pureBlack,
                        accentWash = accentWash,
                        surface = surface,
                        onFailed = { glFailed = true },
                        modifier = modifier,
                        pill = pill,
                        obscuredOverride = obscured,
                    )
                    return
                }
            }
            if (showStaticFallback) {
                moduleGlass.fallback?.let { staticFallback ->
                    StaticFallbackChromeGlass(staticFallback, pureBlack, accentWash, modifier)
                    return
                }
            }
        }
    }
    val color = if (pureBlack) Color.Black else GlassChromeColor
    // the grain only matters on the finer, high quality glass
    val grain = LocalBlurQuality.current == com.mochyy.mochymusic.constants.BlurQuality.HIGH
    val tintAlpha = if (surface == ChromeSurface.MiniPlayer) 0.36f else 0.40f
    Box(
        modifier = modifier.drawWithCache {
            val topSheen = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.20f),
                    Color.White.copy(alpha = 0.04f),
                    Color.Transparent,
                ),
                startY = 0f,
                endY = size.height * 0.50f,
            )
            val bottomSheen = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.08f),
                ),
                startY = size.height * 0.78f,
                endY = size.height,
            )
            onDrawWithContent {
                drawContent()
                drawRect(brush = topSheen)
                drawRect(brush = bottomSheen)
                if (grain) drawRect(brush = FrostGrainBrush, alpha = FrostGrainAlpha)
            }
        }
    ) {
        GlassPillBackground(
            state = state,
            blurRadius = { CrystalFallbackBlurRadius },
            tint = color.copy(alpha = tintAlpha),
            foundationColor = color,
            accentWash = accentWash,
            // Only reaches the margin's outer edge now, too far out to show.
            tileMode = android.graphics.Shader.TileMode.CLAMP,
            bleed = true,
            fallbackBlur = fallbackBlur,
            obscured = obscured,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private const val BuiltInLiquidGlassAgsl = """
uniform shader content;
uniform float2 size;
uniform float margin;
uniform float radius;
uniform float density;
uniform float quality;
layout(color) uniform half4 chrome;
uniform float kind;
uniform float4 pill;
uniform float pillShown;
uniform float pillLift;
uniform float press;
uniform float2 pull;
uniform float morph;

uniform float liquidness;
uniform float tintAlpha;
uniform float bevel;
uniform float strength;
uniform float spread;
uniform float saturation;
uniform float rimAlpha;
uniform float sheen;

float roundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 p) {
    float2 c = size * 0.5;
    float2 box = c - margin;
    float r = min(radius, min(box.x, box.y));
    float2 local = p - c;
    float d = roundedBox(local, box, r);
    if (d > 0.0) { return content.eval(p); }

    float liq = clamp(liquidness, 0.0, 1.0);
    float isPopup = smoothstep(3.5, 4.0, kind) * (1.0 - smoothstep(4.2, 4.8, kind));
    float isButton = smoothstep(2.5, 3.0, kind) * (1.0 - smoothstep(3.5, 4.0, kind));
    float isTabs = smoothstep(4.5, 5.0, kind);

    float bevScale = mix(1.0, 1.18, isPopup) * mix(1.0, 0.82, isButton);
    float bev = max(bevel * bevScale * density, 1.0);
    float t = clamp(1.0 + d / bev, 0.0, 1.0);
    float bend = (1.0 - sqrt(1.0 - t * t)) * (0.28 + 0.72 * liq + 0.45 * morph + 0.22 * press);
    float2 n = float2(
        roundedBox(local + float2(1.0, 0.0), box, r) - roundedBox(local - float2(1.0, 0.0), box, r),
        roundedBox(local + float2(0.0, 1.0), box, r) - roundedBox(local - float2(0.0, 1.0), box, r));
    n = n / max(length(n), 0.0001);
    float2 pullBias = pull * (0.045 * (0.4 + 0.6 * liq));
    float2 offset = n * bend * strength * density * (1.0 - 0.65 * isTabs) + pullBias;

    float pillMask = 0.0;
    float pillEdge = 0.0;
    float pillFacing = 0.5;
    float pillSpread = 0.0;
    if (pillShown > 0.001 && pill.z > pill.x && pill.w > pill.y) {
        float grow = pillLift * 3.5 * density;
        float2 pc = float2((pill.x + pill.z) * 0.5, (pill.y + pill.w) * 0.5);
        float2 pb = float2((pill.z - pill.x) * 0.5 + grow, (pill.w - pill.y) * 0.5 + grow);
        float pr = min(pb.x, pb.y);
        float2 pl = p - pc;
        float pd = roundedBox(pl, pb, pr);
        if (pd < 0.0) {
            pillMask = pillShown * smoothstep(0.0, 1.5 * density, -pd);
            float pBev = max(12.0 * density, 1.0);
            float pt = clamp(1.0 + pd / pBev, 0.0, 1.0);
            float pBend = (1.0 - sqrt(1.0 - pt * pt)) * (0.35 + 0.65 * liq);
            float2 pn = float2(
                roundedBox(pl + float2(1.0, 0.0), pb, pr) - roundedBox(pl - float2(1.0, 0.0), pb, pr),
                roundedBox(pl + float2(0.0, 1.0), pb, pr) - roundedBox(pl - float2(0.0, 1.0), pb, pr));
            pn = pn / max(length(pn), 0.0001);
            float2 mag = -pl * (0.06 + 0.11 * pillLift) * (0.4 + 0.6 * liq) * pillMask;
            offset += mag + pn * pBend * (8.5 + 8.5 * pillLift) * density * pillMask;
            pillEdge = (1.0 - smoothstep(0.0, 1.4 * density, -pd)) * pillMask;
            pillFacing = clamp(dot(pn, normalize(float2(-1.0, -1.2))) * 0.5 + 0.5, 0.0, 1.0);
            pillSpread = pBend * pillMask * (0.04 + 0.06 * pillLift);
        }
    }

    float effSpread = (spread * (0.35 + 0.65 * liq + 0.55 * morph)) * step(0.001, bend) + pillSpread;
    float4 color;
    if (quality > 0.5 && effSpread > 0.001) {
        float4 red = float4(content.eval(p + offset * (1.0 + effSpread)));
        float4 mid = float4(content.eval(p + offset));
        float4 blue = float4(content.eval(p + offset * (1.0 - effSpread)));
        color = float4(red.r, mid.g, blue.b, mid.a);
    } else {
        color = float4(content.eval(p + offset));
    }

    if (isTabs > 0.5) {
        float tabGlow = (0.08 + 0.12 * pillLift) * pillMask;
        color.rgb = mix(color.rgb, float3(color.a), tabGlow);
        return half4(color);
    }

    float luma = dot(color.rgb, float3(0.2126, 0.7152, 0.0722));
    color.rgb = mix(float3(luma), color.rgb, mix(1.15, saturation, liq));

    float4 tint = float4(chrome);
    float deeper = (tint.r + tint.g + tint.b) < 0.01 ? 0.10 : 0.0;
    float popupExtra = isPopup * 0.28;
    color.rgb = mix(color.rgb, tint.rgb * color.a, clamp(tintAlpha + deeper + popupExtra, 0.0, 0.90));

    float edge = 1.0 - smoothstep(0.0, 1.55 * density, -d);
    float topLeft = clamp(dot(n, normalize(float2(-0.85, -1.0))) * 0.5 + 0.5, 0.0, 1.0);
    float botRight = clamp(dot(n, normalize(float2(0.85, 1.0))) * 0.5 + 0.5, 0.0, 1.0);
    float rimLight = clamp(0.28 + 0.72 * pow(max(topLeft, 0.0001), 1.6) + 0.42 * pow(max(botRight, 0.0001), 2.0), 0.0, 1.0);
    float lit = clamp(edge * rimAlpha * mix(0.55, 1.0, liq) * rimLight * (1.0 + 0.22 * press + 0.35 * morph), 0.0, 1.0);
    float down = (local.y + box.y) / max(box.y * 2.0, 1.0);
    float glow = sheen * mix(0.55, 1.0, liq) * (1.0 - smoothstep(0.0, 0.48, down));
    color.rgb = mix(color.rgb, float3(color.a), lit) + glow * color.a;

    if (pillMask > 0.001) {
        float pillBody = (0.16 + 0.12 * pillLift) * pillMask;
        float pillRim = clamp(pillEdge * (0.68 + 0.25 * pillLift) * mix(0.38, 1.0, pillFacing), 0.0, 1.0);
        color.rgb = mix(color.rgb, float3(color.a), pillBody);
        color.rgb = mix(color.rgb, float3(color.a), pillRim);
    }
    return half4(color);
}
"""

private val BuiltInLiquidGlassCompiled: Pair<Boolean, Any?> by lazy {
    val native = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val compiled: Any? = if (native) {
        runCatching { createAgslShader(BuiltInLiquidGlassAgsl) }.getOrNull()
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching { AgslTranspiler.transpile(BuiltInLiquidGlassAgsl) }.getOrNull()
    } else {
        null
    }
    native to compiled
}

private val BuiltInLiquidGlassFallback = com.mochyy.mochymusic.modules.skin.SkinGlassFallback(
    tint = com.mochyy.mochymusic.modules.skin.SkinColor.Fixed(Color(0xA6141416)),
    rim = com.mochyy.mochymusic.modules.skin.SkinColor.Fixed(Color(0x2EFFFFFF)),
    sheen = 0.12f,
)

@Composable
private fun rememberBuiltInLiquidGlass(): com.mochyy.mochymusic.modules.skin.ActiveGlass? {
    if (!com.mochyy.mochymusic.modules.skin.NativePearLook.liquidGlass) return null
    val level = com.mochyy.mochymusic.modules.skin.NativePearLook.liquidness.coerceIn(0f, 1f)
    val onButtons = com.mochyy.mochymusic.modules.skin.NativePearLook.glassButtons
    val onPopups = com.mochyy.mochymusic.modules.skin.NativePearLook.glassPopups
    // quantize to 2% steps so drags never spam allocations while feeling butter smooth
    val step = (level * 50f).toInt()
    return remember(step, onButtons, onPopups) {
        val t = step / 50f
        val (native, compiled) = BuiltInLiquidGlassCompiled
        com.mochyy.mochymusic.modules.skin.ActiveGlass(
            moduleId = "builtin-liquid-glass",
            shader = compiled,
            blurDp = 18f - 14.2f * t,
            marginDp = 22f,
            uniforms = mapOf(
                "liquidness" to t,
                "tintAlpha" to (0.34f - 0.18f * t),
                "bevel" to (16f + 6f * t),
                "strength" to (8f + 13f * t),
                "spread" to (0.02f + 0.055f * t),
                "saturation" to (1.18f + 0.42f * t),
                "rimAlpha" to (0.55f + 0.33f * t),
                "sheen" to (0.08f + 0.06f * t),
            ),
            outline = false,
            shadow = true,
            drawsPill = true,
            isNative = native,
            fallback = BuiltInLiquidGlassFallback,
            shaderSource = BuiltInLiquidGlassAgsl,
            onButtons = onButtons,
            onPopups = onPopups,
            onTabs = true,
        )
    }
}

/** the look's glass while the bars draw it, so a bar can leave out the hairline, shadow or pill the glass draws itself; null while they keep mochy's frost */
@Composable
internal fun rememberChromeModuleGlass(): com.mochyy.mochymusic.modules.skin.ActiveGlass? {
    // android 13+ runs native agsl, 10-12 runs the gles 3.0 fallback, and 7-9 uses an optional static fallback; blur off keeps plain chrome
    val (style) = rememberEnumPreference(ChromeGlassStyleKey, defaultValue = ChromeGlassStyle.FROSTED)
    val (blurOff) = rememberPreference(DisableBlurKey, defaultValue = false)
    if (blurOff || LookTheme.noBlur) return null
    val external = com.mochyy.mochymusic.modules.skin.ActiveSkin.glass
    val glass = if (external != null && style == ChromeGlassStyle.MODULE) external else rememberBuiltInLiquidGlass() ?: return null
    val liveSupported = when {
        glass.isNative -> glass.shader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        else -> glass.shader is TranspiledAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }
    return glass.takeIf { liveSupported || it.fallback != null }
}

/** the bars that share the chrome glass; [kind] is the number a look's glass shader gets for each */
enum class ChromeSurface(val kind: Float) { NavBar(0f), MiniPlayer(1f), WideBar(2f), Button(3f), Popup(4f), Tabs(5f) }

// the chrome's hairline round a rounded rect kept just inside it so the parent's clip can't shave half of it off, alpha fades it for the mini player as it opens
fun DrawScope.drawChromeOutline(
    topLeft: Offset,
    size: Size,
    cornerRadius: Float,
    alpha: Float = 1f,
) {
    // a theme that draws things as lines puts its own line round the bars, square when its corners are
    val line = LookTheme.line?.takeIf { LookTheme.outline > 0.dp }
    if (line != null) {
        val width = LookTheme.outline.toPx()
        val half = width / 2f
        drawRoundRect(
            color = line,
            topLeft = Offset(topLeft.x + half, topLeft.y + half),
            size = Size(size.width - width, size.height - width),
            cornerRadius = CornerRadius(if (LookShapes.square) 0f else (cornerRadius - half).coerceAtLeast(0f)),
            style = Stroke(width),
            alpha = alpha,
        )
        return
    }
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.001f) return
    val width = 1.15.dp.toPx()
    val half = width / 2f
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.48f * a),
                Color.White.copy(alpha = 0.16f * a),
                Color.White.copy(alpha = 0.14f * a),
                Color.White.copy(alpha = 0.34f * a),
            ),
            start = topLeft,
            end = Offset(topLeft.x + size.width, topLeft.y + size.height),
        ),
        topLeft = Offset(topLeft.x + half, topLeft.y + half),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(if (LookShapes.square) 0f else (cornerRadius - half).coerceAtLeast(0f)),
        style = Stroke(width),
    )
}
