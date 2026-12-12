package org.hermestalk.aac.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.hermestalk.aac.R

data class DeviceAlertStatus(
    val isMediaMuted: Boolean = false,
    val batteryPercent: Int? = null,
    val isChargingOrFull: Boolean = false
) {
    val isLowBattery: Boolean
        get() = batteryPercent != null &&
            batteryPercent <= LOW_BATTERY_THRESHOLD_PCT &&
            !isChargingOrFull

    val hasAnyAlert: Boolean
        get() = isMediaMuted || isLowBattery

    companion object {
        const val LOW_BATTERY_THRESHOLD_PCT: Int = 15

        fun computeUnmuteVolume(maxVolume: Int): Int =
            ((maxVolume + 1) / 2).coerceAtLeast(1)
    }
}

private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

/**
 * Lifecycle-aware observer for `STREAM_MUSIC` mute status and low battery (`<= 15%`) alerts (F34).
 * Registers with `ContextCompat.RECEIVER_NOT_EXPORTED` and never changes hardware volume unless the
 * user explicitly taps the Muted pill.
 */
@Composable
fun rememberDeviceAlertStatus(
    enabled: Boolean,
    refreshNonce: Long
): Pair<DeviceAlertStatus, () -> Unit> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(DeviceAlertStatus()) }

    fun refreshNow() {
        if (!enabled) {
            status = DeviceAlertStatus()
            return
        }
        status = probeDeviceAlertStatus(context)
    }

    LaunchedEffect(enabled, refreshNonce) {
        refreshNow()
    }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            status = DeviceAlertStatus()
            return@DisposableEffect onDispose {}
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                refreshNow()
            }
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_VOLUME_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        refreshNow()

        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    val unmuteToHalfVolume: () -> Unit = {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val targetVol = DeviceAlertStatus.computeUnmuteVolume(maxVol)
            audioManager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                targetVol,
                AudioManager.FLAG_SHOW_UI
            )
            refreshNow()
        }
    }

    return status to unmuteToHalfVolume
}

@Composable
fun DeviceStatusAlertPills(
    status: DeviceAlertStatus,
    onUnmuteTapped: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!status.hasAnyAlert) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        if (status.isMediaMuted) {
            Surface(
                onClick = onUnmuteTapped,
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.alert_muted_pill),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 1
                    )
                }
            }
        }

        val batteryPct = status.batteryPercent
        if (status.isLowBattery && batteryPct != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatteryAlert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.alert_low_battery_pill, batteryPct),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun probeDeviceAlertStatus(context: Context): DeviceAlertStatus {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    val muted = if (audioManager != null) {
        audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 ||
            audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
    } else {
        false
    }

    val batteryIntent = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    var pct: Int? = null
    var chargingOrFull = false
    if (batteryIntent != null) {
        val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) {
            pct = ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        }
        val batStatus = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        chargingOrFull = batStatus == BatteryManager.BATTERY_STATUS_CHARGING ||
            batStatus == BatteryManager.BATTERY_STATUS_FULL
    }

    return DeviceAlertStatus(
        isMediaMuted = muted,
        batteryPercent = pct,
        isChargingOrFull = chargingOrFull
    )
}
