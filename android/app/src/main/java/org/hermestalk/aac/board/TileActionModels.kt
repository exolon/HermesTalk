package org.hermestalk.aac.board

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.time.LocalTime

/**
 * Explicit action mode for non-folder tiles (F11 / F47), serialized cleanly in `.obf` JSON
 * via `ext_hermes_tile_action` and `ext_hermes_action_payload`.
 */
enum class TileActionType(val persistedValue: String) {
    SPEAK_TEXT("speak_text"),
    SOUND_EFFECT("sound_effect"),
    SYSTEM_MACRO("system_macro"),
    OPEN_APP("open_app");

    companion object {
        fun fromPersisted(raw: String?): TileActionType? = when (raw?.trim()?.lowercase()) {
            SPEAK_TEXT.persistedValue -> SPEAK_TEXT
            SOUND_EFFECT.persistedValue -> SOUND_EFFECT
            SYSTEM_MACRO.persistedValue -> SYSTEM_MACRO
            OPEN_APP.persistedValue -> OPEN_APP
            else -> null
        }
    }
}

/**
 * Built-in 100% offline expressive sound-effect tiles (F11).
 */
enum class ExpressiveSoundEffect(val payloadId: String) {
    LAUGH("laugh"),
    CHEER("cheer"),
    SIGH_OOPS("sigh_oops"),
    DRUMROLL("drumroll"),
    ATTENTION_CHIME("attention_chime");

    companion object {
        fun fromPayload(raw: String?): ExpressiveSoundEffect =
            entries.firstOrNull { it.payloadId.equals(raw?.trim(), ignoreCase = true) }
                ?: ATTENTION_CHIME
    }
}

/**
 * Built-in 100% offline spoken system macro tiles (F11).
 */
enum class SystemMacroType(val payloadId: String) {
    BATTERY_LEVEL("battery_level"),
    CURRENT_TIME("current_time");

    companion object {
        fun fromPayload(raw: String?): SystemMacroType =
            entries.firstOrNull { it.payloadId.equals(raw?.trim(), ignoreCase = true) }
                ?: BATTERY_LEVEL
    }
}

/**
 * Pure JVM formatter for spoken Battery Level and Current Time system macros (F11)
 * in Greek (`el`) or English (`en`), with permission-free Android [BatteryManager] readout.
 */
object SystemMacroFormatter {

    fun formatMacroSpeech(
        macro: SystemMacroType,
        boardLocale: String?,
        batteryPercent: Int,
        nowTime: LocalTime = LocalTime.now()
    ): String = when (macro) {
        SystemMacroType.BATTERY_LEVEL -> formatBatterySpeech(batteryPercent, boardLocale)
        SystemMacroType.CURRENT_TIME -> formatCurrentTimeSpeech(nowTime.hour, nowTime.minute, boardLocale)
    }

    fun formatBatterySpeech(batteryPercent: Int, boardLocale: String?): String {
        val clamped = batteryPercent.coerceIn(0, 100)
        return if (isEnglishLocale(boardLocale)) {
            "Battery $clamped percent"
        } else {
            "Μπαταρία $clamped τοις εκατό"
        }
    }

    fun formatCurrentTimeSpeech(hour24: Int, minute: Int, boardLocale: String?): String {
        val safeHour24 = ((hour24 % 24) + 24) % 24
        val safeMinute = minute.coerceIn(0, 59)
        val hour12 = when (val mod = safeHour24 % 12) {
            0 -> 12
            else -> mod
        }

        if (isEnglishLocale(boardLocale)) {
            val period = if (safeHour24 < 12) "AM" else "PM"
            return when (safeMinute) {
                0 -> "The time is $hour12 o'clock $period"
                in 1..9 -> "The time is $hour12 oh $safeMinute $period"
                else -> "The time is $hour12:$safeMinute $period"
            }
        }

        return when (safeMinute) {
            0 -> "Η ώρα είναι $hour12 ακριβώς"
            30 -> "Η ώρα είναι $hour12 και μισή"
            15 -> "Η ώρα είναι $hour12 και τέταρτο"
            else -> "Η ώρα είναι $hour12 και $safeMinute"
        }
    }

    /**
     * Reads current device battery percentage via standard [BatteryManager] (zero permissions).
     */
    fun queryBatteryPercent(context: Context): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val direct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (direct in 0..100) return direct

        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) {
            return ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        }
        return 100
    }

    private fun isEnglishLocale(locale: String?): Boolean {
        val norm = locale?.trim()?.lowercase().orEmpty()
        return norm == "en" || norm.startsWith("en-") || norm.startsWith("en_")
    }
}
