package com.mochyy.mochymusic.ui.screens.audiolab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.viewmodels.AudioLabViewModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

@Composable
internal fun BassBoostCard(viewModel: AudioLabViewModel) {
    val fx by viewModel.studioFx.collectAsState()
    val on by animateFloatAsState(if (fx.bassBoostEnabled) 1f else 0f, tween(350), label = "bassOn")
    EffectCard(
        picture = {
            PictureCanvas { t, _ ->
                val cx = size.width / 2f
                val cy = size.height / 2f
                val baseR = size.minDimension * 0.24f
                val pulse = (0.5f + 0.5f * sin(t * 4.2f)) * (0.3f + fx.bassBoostDb / 14f) * on
                val accent = Color.White.copy(alpha = 0.28f + 0.58f * on)
                repeat(3) { ring ->
                    val phase = (t * 0.9f + ring / 3f) % 1f
                    val r = baseR + phase * baseR * 1.45f * (0.6f + 0.4f * on)
                    drawCircle(
                        color = accent.copy(alpha = (1f - phase) * (0.14f + 0.36f * on)),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
                drawCircle(
                    color = accent.copy(alpha = 0.16f + 0.2f * on),
                    radius = baseR * (1f + 0.18f * pulse),
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.5f + 0.45f * on),
                    radius = baseR * (0.48f + 0.12f * pulse),
                    center = Offset(cx, cy),
                )
            }
        },
        header = {
            LabToggleRow(
                stringResource(R.string.fx_bass_boost_title),
                checked = fx.bassBoostEnabled,
                onCheckedChange = { enabled -> viewModel.updateStudioFx { it.copy(bassBoostEnabled = enabled) } },
                highlightKey = "Bass Boost",
            )
        },
        expanded = fx.bassBoostEnabled,
        options = {
            LabChips(
                chips = listOf(
                    LabChip("sub", stringResource(R.string.fx_bass_preset_sub)),
                    LabChip("punchy", stringResource(R.string.fx_bass_preset_punchy)),
                    LabChip("club", stringResource(R.string.fx_bass_preset_club)),
                ),
                selectedKey = when {
                    fx.bassBoostFreqHz == 65f && fx.bassBoostDb == 5.0f -> "sub"
                    fx.bassBoostFreqHz == 85f && fx.bassBoostDb == 4.5f -> "punchy"
                    fx.bassBoostFreqHz == 95f && fx.bassBoostDb == 7.5f -> "club"
                    else -> null
                },
                onSelect = { key ->
                    val (db, hz, punch) = when (key) {
                        "sub" -> Triple(5.0f, 65f, 0.40f)
                        "club" -> Triple(7.5f, 95f, 0.55f)
                        else -> Triple(4.5f, 85f, 0.25f)
                    }
                    viewModel.updateStudioFx { it.copy(bassBoostDb = db, bassBoostFreqHz = hz, bassPunch = punch) }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(
                    stringResource(R.string.fx_bass_gain),
                    "+${String.format("%.1f", fx.bassBoostDb)} dB",
                    fx.bassBoostDb,
                    { v -> viewModel.updateStudioFx { it.copy(bassBoostDb = (v * 2f).toInt() / 2f) } },
                    0f..12f,
                )
                LabSlider(
                    stringResource(R.string.fx_bass_freq),
                    "${fx.bassBoostFreqHz.toInt()} Hz",
                    fx.bassBoostFreqHz,
                    { v -> viewModel.updateStudioFx { it.copy(bassBoostFreqHz = v.toInt().toFloat()) } },
                    45f..160f,
                )
                LabSlider(
                    stringResource(R.string.fx_bass_punch),
                    pct(fx.bassPunch),
                    fx.bassPunch,
                    { v -> viewModel.updateStudioFx { it.copy(bassPunch = v) } },
                    0f..1f,
                )
            }
        },
    )
}

@Composable
internal fun VocalClarityCard(viewModel: AudioLabViewModel) {
    val fx by viewModel.studioFx.collectAsState()
    val on by animateFloatAsState(if (fx.vocalClarityEnabled) 1f else 0f, tween(350), label = "vocalOn")
    EffectCard(
        picture = {
            PictureCanvas { t, _ ->
                val bars = 21
                val gap = size.width / (bars + 2)
                val cy = size.height / 2f
                for (i in 0 until bars) {
                    val norm = (i - bars / 2) / (bars / 2f)
                    val envelope = kotlin.math.exp(-norm * norm * (3.2f - 1.2f * fx.vocalFocus))
                    val wave = 0.45f + 0.55f * kotlin.math.abs(sin(t * 3.1f + i * 0.55f))
                    val h = size.height * (0.14f + (0.28f + 0.36f * fx.vocalAir) * envelope * wave * (0.35f + 0.65f * on))
                    val x = gap * (i + 1.5f)
                    drawRoundRect(
                        color = Color.White.copy(alpha = (0.2f + 0.72f * envelope) * (0.35f + 0.65f * on)),
                        topLeft = Offset(x - 2.dp.toPx(), cy - h / 2f),
                        size = Size(4.dp.toPx(), h),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }
        },
        header = {
            LabToggleRow(
                stringResource(R.string.fx_vocal_clarity_title),
                checked = fx.vocalClarityEnabled,
                onCheckedChange = { enabled -> viewModel.updateStudioFx { it.copy(vocalClarityEnabled = enabled) } },
                highlightKey = "Vocal Clarity",
            )
        },
        expanded = fx.vocalClarityEnabled,
        options = {
            LabPanel {
                LabSlider(
                    stringResource(R.string.fx_vocal_focus),
                    pct(fx.vocalFocus),
                    fx.vocalFocus,
                    { v -> viewModel.updateStudioFx { it.copy(vocalFocus = v) } },
                    0f..1f,
                )
                LabSlider(
                    stringResource(R.string.fx_vocal_air),
                    pct(fx.vocalAir),
                    fx.vocalAir,
                    { v -> viewModel.updateStudioFx { it.copy(vocalAir = v) } },
                    0f..1f,
                )
            }
        },
    )
}

@Composable
internal fun TubeWarmthCard(viewModel: AudioLabViewModel) {
    val fx by viewModel.studioFx.collectAsState()
    val on by animateFloatAsState(if (fx.tubeWarmthEnabled) 1f else 0f, tween(350), label = "tubeOn")
    EffectCard(
        picture = {
            PictureCanvas { t, _ ->
                val path = Path()
                val cy = size.height / 2f
                val amp = size.height * 0.34f
                val drive = 1.0 + fx.tubeDrive * 3.8 * on
                val bias = fx.tubeDrive * 0.22 * on
                val steps = 80
                for (i in 0..steps) {
                    val xNorm = i.toFloat() / steps
                    val x = xNorm * size.width
                    val raw = sin(xNorm * 4f * PI + t * 2.2f)
                    val shaped = if (on > 0.01f) (tanh(raw * drive + bias) - tanh(bias)) / tanh(drive) else raw
                    val y = cy - (shaped * amp).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = Color(0xFFFFC166).copy(alpha = 0.25f + 0.7f * on),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        },
        header = {
            LabToggleRow(
                stringResource(R.string.fx_tube_warmth_title),
                checked = fx.tubeWarmthEnabled,
                onCheckedChange = { enabled -> viewModel.updateStudioFx { it.copy(tubeWarmthEnabled = enabled) } },
                highlightKey = "Tube Warmth",
            )
        },
        expanded = fx.tubeWarmthEnabled,
        options = {
            LabPanel {
                LabSlider(
                    stringResource(R.string.fx_tube_drive),
                    pct(fx.tubeDrive),
                    fx.tubeDrive,
                    { v -> viewModel.updateStudioFx { it.copy(tubeDrive = v) } },
                    0f..1f,
                )
                LabSlider(
                    stringResource(R.string.fx_tube_mix),
                    pct(fx.tubeMix),
                    fx.tubeMix,
                    { v -> viewModel.updateStudioFx { it.copy(tubeMix = v) } },
                    0f..1f,
                )
            }
        },
    )
}

@Composable
internal fun StereoWidenerCard(viewModel: AudioLabViewModel) {
    val fx by viewModel.studioFx.collectAsState()
    val on by animateFloatAsState(if (fx.stereoWidthEnabled) 1f else 0f, tween(350), label = "wideOn")
    EffectCard(
        picture = {
            PictureCanvas { t, _ ->
                val cx = size.width / 2f
                val cy = size.height / 2f
                val spread = (0.35f + 0.65f * fx.stereoWidth / 2f) * size.width * 0.36f * (0.45f + 0.55f * on)
                val breath = 1f + 0.06f * sin(t * 2.5f) * on
                val left = Offset(cx - spread * breath, cy)
                val right = Offset(cx + spread * breath, cy)
                drawLine(
                    color = Color.White.copy(alpha = 0.25f + 0.3f * on),
                    start = left,
                    end = right,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(Color.White.copy(alpha = 0.3f + 0.65f * on), 9.dp.toPx(), left)
                drawCircle(Color.White.copy(alpha = 0.3f + 0.65f * on), 9.dp.toPx(), right)
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f + 0.2f * on),
                    radius = (spread * 0.45f).coerceAtLeast(14.dp.toPx()),
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        },
        header = {
            LabToggleRow(
                stringResource(R.string.fx_stereo_width_title),
                checked = fx.stereoWidthEnabled,
                onCheckedChange = { enabled -> viewModel.updateStudioFx { it.copy(stereoWidthEnabled = enabled) } },
                highlightKey = "Stereo Widener",
            )
        },
        expanded = fx.stereoWidthEnabled,
        options = {
            LabChips(
                chips = listOf(
                    LabChip("narrow", stringResource(R.string.fx_width_narrow)),
                    LabChip("normal", stringResource(R.string.fx_width_normal)),
                    LabChip("wide", stringResource(R.string.fx_width_wide)),
                    LabChip("ultra", stringResource(R.string.fx_width_ultra)),
                ),
                selectedKey = when (fx.stereoWidth) {
                    0.65f -> "narrow"
                    1.0f -> "normal"
                    1.35f -> "wide"
                    1.75f -> "ultra"
                    else -> null
                },
                onSelect = { key ->
                    val w = when (key) {
                        "narrow" -> 0.65f
                        "normal" -> 1.0f
                        "ultra" -> 1.75f
                        else -> 1.35f
                    }
                    viewModel.updateStudioFx { it.copy(stereoWidth = w) }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(
                    stringResource(R.string.fx_stereo_width_title),
                    pct(fx.stereoWidth),
                    fx.stereoWidth,
                    { v -> viewModel.updateStudioFx { it.copy(stereoWidth = (v * 20f).toInt() / 20f) } },
                    0f..2f,
                )
                LabToggleRow(
                    stringResource(R.string.fx_bass_mono_lock),
                    checked = fx.bassMonoLock,
                    onCheckedChange = { locked -> viewModel.updateStudioFx { it.copy(bassMonoLock = locked) } },
                )
            }
        },
    )
}

@Composable
internal fun EchoDelayCard(viewModel: AudioLabViewModel) {
    val fx by viewModel.studioFx.collectAsState()
    val on by animateFloatAsState(if (fx.echoEnabled) 1f else 0f, tween(350), label = "echoOn")
    EffectCard(
        picture = {
            PictureCanvas { t, _ ->
                val count = 5
                val padX = size.width * 0.14f
                val span = size.width - padX * 2f
                val cy = size.height / 2f
                for (i in 0 until count) {
                    val decay = Math.pow((0.35 + fx.echoFeedback * 0.55), i.toDouble()).toFloat()
                    val x = padX + span * (i / (count - 1f))
                    val yShift = if (fx.echoPingPong) {
                        (if (i % 2 == 0) -1f else 1f) * size.height * 0.18f * on
                    } else 0f
                    val pulse = 0.75f + 0.25f * cos(t * 3.5f - i * 0.8f)
                    val r = (18.dp.toPx() * decay * pulse).coerceAtLeast(3.dp.toPx())
                    drawCircle(
                        color = Color.White.copy(alpha = (decay * (0.28f + 0.65f * on)).coerceIn(0.08f, 0.95f)),
                        radius = r,
                        center = Offset(x, cy + yShift),
                    )
                }
            }
        },
        header = {
            LabToggleRow(
                stringResource(R.string.fx_echo_title),
                checked = fx.echoEnabled,
                onCheckedChange = { enabled -> viewModel.updateStudioFx { it.copy(echoEnabled = enabled) } },
                highlightKey = "Echo Delay",
            )
        },
        expanded = fx.echoEnabled,
        options = {
            LabPanel {
                LabSlider(
                    stringResource(R.string.fx_echo_delay),
                    "${fx.echoDelayMs.toInt()} ms",
                    fx.echoDelayMs,
                    { v -> viewModel.updateStudioFx { it.copy(echoDelayMs = (v / 10f).toInt() * 10f) } },
                    60f..600f,
                )
                LabSlider(
                    stringResource(R.string.fx_echo_feedback),
                    pct(fx.echoFeedback),
                    fx.echoFeedback,
                    { v -> viewModel.updateStudioFx { it.copy(echoFeedback = v) } },
                    0f..0.75f,
                )
                LabSlider(
                    stringResource(R.string.fx_echo_mix),
                    pct(fx.echoMix),
                    fx.echoMix,
                    { v -> viewModel.updateStudioFx { it.copy(echoMix = v) } },
                    0f..0.7f,
                )
                LabToggleRow(
                    stringResource(R.string.fx_echo_ping_pong),
                    checked = fx.echoPingPong,
                    onCheckedChange = { pp -> viewModel.updateStudioFx { it.copy(echoPingPong = pp) } },
                )
            }
        },
    )
}
