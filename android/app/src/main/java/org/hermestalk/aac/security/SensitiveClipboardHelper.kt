package org.hermestalk.aac.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

/**
 * Copies user-composed AAC sentences or history phrases using Android's API 33+
 * `ClipDescription.EXTRA_IS_SENSITIVE` flag so system clipboard overlays hide phrase previews (F75).
 */
object SensitiveClipboardHelper {

    fun shouldMarkSensitive(sdkInt: Int): Boolean =
        sdkInt >= Build.VERSION_CODES.TIRAMISU

    fun copySensitivePhrase(
        context: Context,
        label: String,
        text: String
    ): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        val clip = ClipData.newPlainText(label, clean).apply {
            if (shouldMarkSensitive(Build.VERSION.SDK_INT)) {
                description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
        }
        clipboard.setPrimaryClip(clip)
        return true
    }
}
