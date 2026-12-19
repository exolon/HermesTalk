package org.hermestalk.aac.ui.state

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Pure policy deciding when the top system status bar should be hidden.
 * Always restores the status bar while Caregiver Settings is open so Wi-Fi and battery remain visible.
 */
object SystemBarVisibilityPolicy {
    fun shouldHideStatusBar(
        fullScreenEnabled: Boolean,
        isCaregiverSettingsOpen: Boolean,
        isOnboardingOpen: Boolean = false
    ): Boolean = fullScreenEnabled && !isCaregiverSettingsOpen && !isOnboardingOpen
}

/**
 * Applies Full Screen status-bar visibility without ever hiding the bottom navigation/gesture bar,
 * and keeps status/navigation bar icon contrast aligned with the resolved Light/Dark theme.
 */
@Composable
fun ApplySystemBarsEffect(
    hideStatusBar: Boolean,
    isDarkTheme: Boolean
) {
    val view = LocalView.current
    val activity = remember(view) { view.context.findActivity() }
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: activity?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.isAppearanceLightStatusBars = !isDarkTheme
        controller.isAppearanceLightNavigationBars = !isDarkTheme

        // Hide ONLY the top status bar when Full Screen is active; always keep navigation bar visible
        if (hideStatusBar) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
        controller.show(WindowInsetsCompat.Type.navigationBars())
    }
}

/**
 * Reads Android's system Reduced Motion preference (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`).
 */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        isSystemReducedMotionEnabled(context)
    }
}

fun isSystemReducedMotionEnabled(context: Context): Boolean = runCatching {
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    )
    scale == 0f
}.getOrDefault(false)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
