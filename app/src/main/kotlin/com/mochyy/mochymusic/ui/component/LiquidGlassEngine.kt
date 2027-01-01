// LiquidGlassEngine.kt
// Rebuilt iOS 26-inspired optical Liquid Glass engine for Mochy Music:
// convex glass dome height-field refraction, bevel-only 3-channel prism dispersion,
// dual-angle Fresnel specular rim, adaptive luminance contrast protection, and interactive pill lens.

package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.mochyy.mochymusic.modules.skin.ActiveGlass
import com.mochyy.mochymusic.modules.skin.NativePearLook
import com.mochyy.mochymusic.modules.skin.SkinColor
import com.mochyy.mochymusic.modules.skin.SkinGlassFallback
import kotlin.math.abs

enum class LiquidGlassPreset(val refraction: Float, val blur: Float) {
    FROSTED(refraction = 0.35f, blur = 0.78f),
    BALANCED(refraction = 0.72f, blur = 0.36f),
    CRYSTAL(refraction = 0.96f, blur = 0.10f);

    companion object {
        fun matching(refraction: Float, blur: Float, tolerance: Float = 0.045f): LiquidGlassPreset? =
            entries.firstOrNull { abs(it.refraction - refraction) <= tolerance && abs(it.blur - blur) <= tolerance }
    }
}

@Immutable
internal data class OpticalGlassParams(
    val blurDp: Float,
    val uniforms: Map<String, Float>,
)

internal object LiquidGlassEngine {

    const val DefaultRefraction = 0.72f
    const val DefaultBlur = 0.36f

    // physically-inspired iOS 26 optical Liquid Glass AGSL shader
    // compiles natively via RuntimeShader on Android 13+ and transpiles cleanly to GLES 3.00 on Android 10-12
    internal const val OpticalGlassAgsl = """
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

uniform float refraction;
uniform float frost;
uniform float dispersion;
uniform float tintBase;
uniform float rimStrength;
uniform float sheenStrength;

// Exact analytical rounded-box SDF (x = signed distance, yz = unit outward normal) in 1 pass instead of 5 finite-difference evals
float3 roundedBoxGrad(float2 p, float2 b, float r) {
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 q = abs(p) - b + r;
    float2 w = max(q, 0.0);
    float lenW = length(w);
    float d = lenW + min(max(q.x, q.y), 0.0) - r;
    float2 g = (q.x > q.y) ? float2(1.0, 0.0) : float2(0.0, 1.0);
    if (lenW > 0.0001) { g = w / lenW; }
    return float3(d, s * g);
}

float2 safeClamp(float2 pt, float2 bounds) {
    return clamp(pt, float2(1.0), max(bounds - float2(1.0), float2(1.0)));
}

half4 main(float2 p) {
    float ref = clamp(refraction, 0.0, 1.0);
    float fr = clamp(frost, 0.0, 1.0);
    float isButton = smoothstep(2.5, 3.0, kind) * (1.0 - smoothstep(3.5, 4.0, kind));
    float isPopup  = smoothstep(3.5, 4.0, kind) * (1.0 - smoothstep(4.2, 4.8, kind));
    float isTabs   = smoothstep(4.5, 5.0, kind);

    // Tab icon lens pass: leave everything outside the lifted pill untouched so inactive icons stay crisp
    if (isTabs > 0.5) {
        if (pillShown <= 0.001 || pillLift <= 0.004 || pill.z <= pill.x || pill.w <= pill.y) {
            return content.eval(p);
        }
        float tGrow = pillLift * 4.5 * density;
        float2 tpc = float2((pill.x + pill.z) * 0.5, (pill.y + pill.w) * 0.5);
        float2 tpb = max(float2((pill.z - pill.x) * 0.5 + tGrow, (pill.w - pill.y) * 0.5 + tGrow), float2(1.0));
        float tpr = min(tpb.x, tpb.y);
        float2 tpl = p - tpc;
        float3 tpg = roundedBoxGrad(tpl, tpb, tpr);
        float tpd = tpg.x;
        if (tpd > 0.75) { return content.eval(p); }

        float tMask = pillShown * clamp(0.5 - tpd, 0.0, 1.0);
        float tpBev = clamp(tpr * 0.85, 8.0 * density, 20.0 * density);
        float tpu = clamp(1.0 + tpd / tpBev, 0.0, 1.0);
        float tph = sqrt(max(1.0 - tpu * tpu, 0.0001));
        float tpSlope = tpu / max(tph, 0.28);
        float2 tpn = tpg.yz;

        float2 tMag = -tpl * (0.07 + 0.13 * pillLift) * (0.35 + 0.65 * ref);
        float2 tOff = (tMag + tpn * tpSlope * (3.8 + 4.8 * pillLift) * (0.35 + 0.65 * ref) * density) * tMask;
        float tSplit = dispersion * (0.45 + 0.75 * pillLift) * tpu * tMask;

        float4 tc;
        if (quality > 0.5 && tSplit > 0.004) {
            float4 tr = float4(content.eval(safeClamp(p + tOff * (1.0 + tSplit), size)));
            float4 tg = float4(content.eval(safeClamp(p + tOff, size)));
            float4 tb = float4(content.eval(safeClamp(p + tOff * (1.0 - tSplit), size)));
            tc = float4(tr.r, tg.g, tb.b, max(tg.a, max(tr.a, tb.a)));
        } else {
            tc = float4(content.eval(safeClamp(p + tOff, size)));
        }
        float tHighlight = (0.07 + 0.13 * pillLift) * tMask * tc.a;
        tc.rgb = min(tc.rgb + float3(tHighlight), float3(tc.a));
        return half4(tc);
    }

    float2 c = size * 0.5;
    float2 box = max(c - margin, float2(1.0));
    float r = clamp(radius, 1.0, min(box.x, box.y));
    float2 local = p - c;
    float3 dg = roundedBoxGrad(local, box, r);
    float d = dg.x;
    if (d > 0.75) { return content.eval(p); }

    // Main optical convex glass dome height-field
    float minHalf = min(box.x, box.y);
    float bevelRatio = mix(0.66, 0.36, isPopup);
    float bevelPx = clamp(minHalf * bevelRatio * mix(1.0, 0.90, isButton), 10.0 * density, 26.0 * density);
    float u = clamp(1.0 + d / bevelPx, 0.0, 1.0);
    float domeH = sqrt(max(1.0 - u * u, 0.0001));
    float slope = u / max(domeH, 0.25);
    float2 n = dg.yz;

    // Dual-zone Snell refraction: gentle inward interior magnification + outward convex rim edge-wrap
    float opticalGain = (0.14 + 0.86 * ref) * (1.0 + 0.42 * morph + 0.20 * press);
    float interiorMag = (1.0 - u) * (1.0 - isPopup * 0.72) * 0.032 * opticalGain;
    float edgeWrap = slope * (4.2 + 7.2 * ref) * opticalGain * density * mix(1.0, 0.82, isPopup);
    float2 pullBias = pull * (0.042 * (0.35 + 0.65 * ref));
    float2 offset = -local * interiorMag + n * edgeWrap + pullBias;

    // Interactive floating tab pill lens inside the bar
    float pillMask = 0.0;
    float pillEdge = 0.0;
    float pillU = 0.0;
    float pillFacing = 0.5;
    float pillDisp = 0.0;
    if (pillShown > 0.001 && pill.z > pill.x && pill.w > pill.y) {
        float grow = pillLift * 4.2 * density;
        float2 pc = float2((pill.x + pill.z) * 0.5, (pill.y + pill.w) * 0.5);
        float2 pb = max(float2((pill.z - pill.x) * 0.5 + grow, (pill.w - pill.y) * 0.5 + grow), float2(1.0));
        float pr = min(pb.x, pb.y);
        float2 pl = p - pc;
        float3 pg = roundedBoxGrad(pl, pb, pr);
        float pd = pg.x;
        if (pd < 0.5) {
            pillMask = pillShown * smoothstep(0.5, -1.2 * density, pd);
            float pBev = clamp(pr * 0.80, 9.0 * density, 20.0 * density);
            pillU = clamp(1.0 + pd / pBev, 0.0, 1.0);
            float pH = sqrt(max(1.0 - pillU * pillU, 0.0001));
            float pSlope = pillU / max(pH, 0.28);
            float2 pn = pg.yz;

            float pGain = (0.35 + 0.65 * ref);
            float2 pMag = -pl * (0.055 + 0.13 * pillLift) * pGain * pillMask;
            offset += pMag + pn * pSlope * (3.2 + 5.2 * pillLift) * pGain * density * pillMask;
            pillEdge = (1.0 - smoothstep(0.0, 1.35 * density, -pd)) * pillMask;
            pillFacing = clamp(dot(pn, float2(-0.6149, -0.7886)) * 0.5 + 0.5, 0.0, 1.0);
            pillDisp = pillU * pillMask * dispersion * (0.45 + 0.85 * pillLift);
        }
    }

    // 3-wavelength optical prism dispersion concentrated strictly in steep curved bevel & lens zones
    float bevelDisp = u * u * dispersion * (0.35 + 0.65 * ref + 0.65 * morph) * (1.0 - fr * 0.45);
    float totalDisp = clamp(bevelDisp + pillDisp, 0.0, 0.26);

    float4 color;
    if (quality > 0.5 && totalDisp > 0.004) {
        float2 pR = safeClamp(p + offset * (1.0 + totalDisp), size);
        float2 pG = safeClamp(p + offset, size);
        float2 pB = safeClamp(p + offset * (1.0 - totalDisp), size);
        float4 rS = float4(content.eval(pR));
        float4 gS = float4(content.eval(pG));
        float4 bS = float4(content.eval(pB));
        color = float4(rS.r, gS.g, bS.b, gS.a);
    } else {
        color = float4(content.eval(safeClamp(p + offset, size)));
    }

    // Guarantee opaque glass interior even when the sampled backdrop has transparent gaps (e.g. OLED gutters),
    // preventing alpha=0 holes from erasing the obsidian tint and 360-degree Fresnel specular rim.
    float4 tint = float4(chrome);
    if (color.a < 0.999) {
        color.rgb = color.rgb + tint.rgb * (1.0 - color.a);
        color.a = 1.0;
    }

    // Subtle vibrancy preservation (full quality); on low tier skip extra saturation mix to save GPU ALU
    float luma = dot(color.rgb, float3(0.2126, 0.7152, 0.0722));
    if (quality > 0.5) {
        float sat = mix(1.06, 1.36, ref * (1.0 - fr * 0.55));
        color.rgb = clamp(mix(float3(luma), color.rgb, sat), 0.0, 1.0);
    }

    // Adaptive luminance-aware obsidian glass absorption:
    // stays whisper-thin over OLED black, automatically deepens over bright covers so white icons stay crisp
    float brightGuard = smoothstep(0.38, 0.86, luma) * mix(0.26, 0.14, fr);
    float popupExtra = isPopup * mix(0.28, 0.18, fr);
    float buttonTrim = isButton * -0.05;
    float absAlpha = clamp(tintBase + brightGuard + popupExtra + buttonTrim, 0.06, 0.86);
    color.rgb = mix(color.rgb, tint.rgb * color.a, absAlpha);

    // Dual-angle physical Fresnel specular rim (pre-normalized studio top-left key light + bottom-right bounce)
    float u2 = u * u;
    float hairline = 1.0 - smoothstep(0.0, 1.35 * density, -d);
    float keyLight = clamp(dot(n, float2(-0.5844, -0.8115)) * 0.5 + 0.5, 0.0, 1.0);
    float bounceLight = clamp(dot(n, float2(0.5844, 0.8115)) * 0.5 + 0.5, 0.0, 1.0);
    float angular = 0.20 + 0.82 * (keyLight * keyLight) + 0.44 * (bounceLight * bounceLight);
    float sceneEnergy = 0.72 + 0.28 * luma;
    float fresnelBody = quality > 0.5 ? (u2 * u * (0.14 + 0.16 * ref) * (1.0 - fr * 0.35)) : 0.0;
    float rimGlow = clamp((hairline * rimStrength * angular + fresnelBody * (0.55 + 0.45 * angular)) * sceneEnergy * (1.0 + 0.22 * press + 0.38 * morph), 0.0, 0.92);

    // Top convex specular sheen + delicate lower internal caustic catchlight
    float down = clamp((local.y + box.y) / max(box.y * 2.0, 1.0), 0.0, 1.0);
    float topSheen = sheenStrength * (1.0 - smoothstep(0.0, 0.40, down)) * (1.0 - u * 0.35);
    float bottomCaustic = quality > 0.5 ? (0.055 * (1.0 - fr * 0.65) * u2 * smoothstep(0.52, 1.0, down) * (0.6 + 0.4 * ref)) : 0.0;

    color.rgb = mix(color.rgb, float3(color.a), rimGlow) + (topSheen + bottomCaustic) * color.a;

    // Active tab optical pill volume & sculpted specular edge
    if (pillMask > 0.001) {
        float pillBody = (0.11 + 0.11 * pillLift + 0.06 * pillU * pillU) * pillMask;
        float pillRim = clamp(pillEdge * (0.48 + 0.38 * pillLift) * mix(0.32, 1.0, pillFacing), 0.0, 0.90);
        color.rgb = mix(color.rgb, float3(color.a), pillBody);
        color.rgb = mix(color.rgb, float3(color.a), pillRim);
    }

    // Anti-aliased edge blend for unclipped popups and floating cards
    float aa = clamp(0.5 - d, 0.0, 1.0);
    if (aa < 0.999) {
        float4 behind = float4(content.eval(p));
        color = mix(behind, color, aa);
    }
    return half4(clamp(color, 0.0, 1.0));
}
"""

    private val compiled: Pair<Boolean, Any?> by lazy {
        val native = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val shader: Any? = if (native) {
            runCatching { createAgslShader(OpticalGlassAgsl) }.getOrNull()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { AgslTranspiler.transpile(OpticalGlassAgsl) }.getOrNull()
        } else {
            null
        }
        native to shader
    }

    private val fallback = SkinGlassFallback(
        tint = SkinColor.Fixed(Color(0xA8131316)),
        rim = SkinColor.Fixed(Color(0x36FFFFFF)),
        sheen = 0.13f,
    )

    internal fun computeOpticalParams(refraction: Float, blur: Float): OpticalGlassParams {
        val ref = refraction.coerceIn(0f, 1f)
        val fr = blur.coerceIn(0f, 1f)
        // quadratic blur curve gives ultra-fine control in the crystal 1..8dp zone while reaching rich 24dp frost
        val blurDp = 1.4f + 22.6f * (fr * (0.45f + 0.55f * fr))
        val uniforms = mapOf(
            "refraction" to ref,
            "frost" to fr,
            "dispersion" to (0.015f + 0.105f * ref),
            "tintBase" to (0.12f + 0.30f * fr),
            "rimStrength" to (0.34f + 0.44f * ref * (1f - fr * 0.25f)),
            "sheenStrength" to (0.045f + 0.075f * (1f - fr * 0.55f) * (0.45f + 0.55f * ref)),
        )
        return OpticalGlassParams(blurDp = blurDp, uniforms = uniforms)
    }

    @Composable
    fun rememberBuiltInGlass(): ActiveGlass? {
        if (!NativePearLook.liquidGlass) return null
        val refStep = (NativePearLook.refraction.coerceIn(0f, 1f) * 50f).toInt()
        val blurStep = (NativePearLook.glassBlur.coerceIn(0f, 1f) * 50f).toInt()
        val onButtons = NativePearLook.glassButtons
        val onPopups = NativePearLook.glassPopups
        return remember(refStep, blurStep, onButtons, onPopups) {
            val params = computeOpticalParams(refStep / 50f, blurStep / 50f)
            val (native, shader) = compiled
            ActiveGlass(
                moduleId = "builtin-liquid-glass-v2",
                shader = shader,
                blurDp = params.blurDp,
                marginDp = 14f,
                uniforms = params.uniforms,
                outline = false,
                shadow = true,
                drawsPill = true,
                isNative = native,
                fallback = fallback,
                shaderSource = OpticalGlassAgsl,
                onButtons = onButtons,
                onPopups = onPopups,
                onTabs = true,
            )
        }
    }
}
