package dev.goodwy.callrecorder.ui.common

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.snapshotFlow
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.core.controller.util.PreferenceManagerProvider

/**
 * Rill Phone own Scroll Haptics setting (Settings → Vibration → Scroll Haptics) lives in
 * the shared "rill_prefs" DataStore, owned by the :core module's PreferenceManager. The
 * recorder module reads it through PreferenceManagerProvider so both modules see exactly
 * the same value and react to changes via PreferenceManager.settingsChanged.
 */
private fun isScrollHapticsEnabled(context: Context): Boolean =
    PreferenceManagerProvider.get(context)
        .getBoolean(PreferenceManager.KEY_SCROLL_HAPTICS, false)

private fun scrollHapticStrength(context: Context): Int =
    PreferenceManagerProvider.get(context)
        .getInt(PreferenceManager.KEY_SCROLL_HAPTIC_STRENGTH, 60)

private fun performScrollHapticTick(context: Context, amplitude: Int) {
    try {
        val clampedAmplitude = amplitude.coerceIn(1, 255)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(VibratorManager::class.java)
            vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(10, clampedAmplitude))
        } else {
            val vibrator = context.getSystemService(Vibrator::class.java)
            vibrator?.vibrate(VibrationEffect.createOneShot(10, clampedAmplitude))
        }
    } catch (_: Exception) {}
}

/**
 * Light haptic "tick" while scrolling a [LazyListState]-backed list, gated by Rill Phone
 * Scroll Haptics setting (Settings → Vibration → Scroll Haptics) — the same toggle that
 * controls scroll haptics everywhere else in the app, now also covering the Recordings list
 * and the Call Recording Settings screen.
 */
@Composable
fun ScrollHapticsEffect(listState: LazyListState) {
    val context = LocalContext.current
    val density = LocalDensity.current

    val pxPerCm = with(density) { (160f / 2.54f).dp.toPx() }
    val pxThreshold = (1.5f * pxPerCm).coerceAtLeast(8f)

    LaunchedEffect(listState) {
        var lastAbsolutePx = 0f
        var hapticBucket = 0f
        var initialized = false

        snapshotFlow {
            val info = listState.layoutInfo
            val firstItem = info.visibleItemsInfo.firstOrNull()
            val itemSize = firstItem?.size?.toFloat()?.takeIf { it > 0f }
                ?: info.viewportSize.height.toFloat().takeIf { it > 0f }
                ?: 1f
            val index = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            index * itemSize + offset
        }.collect { absolutePx ->
            if (!initialized) {
                lastAbsolutePx = absolutePx
                initialized = true
                return@collect
            }
            val delta = kotlin.math.abs(absolutePx - lastAbsolutePx)
            lastAbsolutePx = absolutePx
            if (!isScrollHapticsEnabled(context)) {
                hapticBucket = 0f
                return@collect
            }
            hapticBucket += delta
            if (hapticBucket >= pxThreshold) {
                val count = (hapticBucket / pxThreshold).toInt()
                hapticBucket -= count * pxThreshold
                performScrollHapticTick(context, scrollHapticStrength(context))
            }
        }
    }
}
