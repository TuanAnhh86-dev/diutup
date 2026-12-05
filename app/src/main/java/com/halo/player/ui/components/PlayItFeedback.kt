package com.halo.player.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.halo.player.ui.theme.DarkSurfaceVariant
import com.halo.player.ui.theme.OfflineGreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

object PlayItSoundFeedback {
    private const val SAMPLE_RATE = 24_000
    private val soundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val pullPopSamples: ShortArray by lazy {
        synthesizeSweep(startHz = 520.0, endHz = 780.0, durationMs = 42, amplitude = 0.20)
    }

    private val refreshDoneSamples: ShortArray by lazy {
        val first = synthesizeSweep(startHz = 660.0, endHz = 740.0, durationMs = 36, amplitude = 0.16)
        val gap = ShortArray((SAMPLE_RATE * 18) / 1000)
        val second = synthesizeSweep(startHz = 880.0, endHz = 1046.0, durationMs = 56, amplitude = 0.18)
        first + gap + second
    }

    private val softTickSamples: ShortArray by lazy {
        synthesizeSweep(startHz = 440.0, endHz = 510.0, durationMs = 24, amplitude = 0.14)
    }

    fun playRefreshPull(context: Context) {
        playSamplesAsync(context, pullPopSamples)
    }

    fun playRefreshComplete(context: Context) {
        playSamplesAsync(context, refreshDoneSamples)
    }

    fun playSoftTick(context: Context) {
        playSamplesAsync(context, softTickSamples)
    }

    private fun playSamplesAsync(context: Context, samples: ShortArray) {
        soundScope.launch {
            runCatching {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
                    return@runCatching
                }

                val byteCount = samples.size * 2
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val format = AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(byteCount)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(samples, 0, samples.size)
                track.play()
                val durationMs = (samples.size * 1000L) / SAMPLE_RATE
                delay(durationMs + 50L)
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    private fun synthesizeSweep(
        startHz: Double,
        endHz: Double,
        durationMs: Int,
        amplitude: Double
    ): ShortArray {
        val sampleCount = ((SAMPLE_RATE * durationMs) / 1000).coerceAtLeast(1)
        val out = ShortArray(sampleCount)
        var phase = 0.0
        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleCount.toDouble()
            val freq = startHz + (endHz - startHz) * t
            phase += (2.0 * PI * freq) / SAMPLE_RATE
            // Smooth Hann-like envelope eliminates click artifacts
            val envelope = sin(PI * t)
            val value = sin(phase) * envelope * amplitude * Short.MAX_VALUE
            out[i] = value.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayItPullToRefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val pullState = rememberPullToRefreshState()

    var wasRefreshing by remember { mutableStateOf(false) }
    var triggeredSoundForThreshold by remember { mutableStateOf(false) }

    LaunchedEffect(pullState.distanceFraction >= 1.0f, isRefreshing) {
        val crossedThreshold = pullState.distanceFraction >= 1.0f
        if (crossedThreshold && !triggeredSoundForThreshold && !isRefreshing) {
            triggeredSoundForThreshold = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            PlayItSoundFeedback.playRefreshPull(context)
        } else if (!crossedThreshold) {
            triggeredSoundForThreshold = false
        }
    }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing && !wasRefreshing) {
            wasRefreshing = true
            if (!triggeredSoundForThreshold) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                PlayItSoundFeedback.playRefreshPull(context)
            }
        } else if (!isRefreshing && wasRefreshing) {
            wasRefreshing = false
            PlayItSoundFeedback.playRefreshComplete(context)
        }
    }

    val pullOffsetPx by animateFloatAsState(
        targetValue = with(density) {
            val fraction = if (isRefreshing) 0.45f else pullState.distanceFraction.coerceIn(0f, 1.15f)
            (fraction * 22.dp.toPx())
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pull_refresh_elastic_offset"
    )

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isRefreshing,
                containerColor = DarkSurfaceVariant,
                color = OfflineGreen,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = pullOffsetPx }
        ) {
            content()
        }
    }
}
