package org.hermestalk.aac.ui.state

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Ensures full-screen Compose [androidx.compose.ui.window.Dialog] windows span MATCH_PARENT
 * edge-to-edge with short-edge display cutout support, proper IME resize mode, and explicitly
 * re-dispatches system WindowInsets so `statusBars`, `displayCutout`, `navigationBars`, and
 * `ime` report accurate bounds (T65 / U16).
 */
@Composable
fun EdgeToEdgeDialogWindowEffect() {
    val view = LocalView.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    SideEffect {
        dialogWindow?.let { window ->
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            @Suppress("DEPRECATION")
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            // Use LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS on API 30-34 (API 35+ enforces ALWAYS natively);
            // avoid calling deprecated SHORT_EDGES on API 30+ to keep Play Console edge-to-edge clean.
            if (Build.VERSION.SDK_INT in Build.VERSION_CODES.R until Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else if (Build.VERSION.SDK_INT in Build.VERSION_CODES.P until Build.VERSION_CODES.R) {
                window.attributes = window.attributes.apply {
                    @Suppress("DEPRECATION")
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
    }
    LaunchedEffect(dialogWindow) {
        dialogWindow?.decorView?.let { ViewCompat.requestApplyInsets(it) }
    }
}

/**
 * Computes reliable bottom navigation-bar and IME inset heights inside a full-screen Compose
 * [androidx.compose.ui.window.Dialog], falling back to the host [Activity]'s root window insets
 * if the dialog window ever reports 0px navigation-bar height on an OEM Android build (U16).
 */
@Composable
fun rememberDialogBottomInsetsDp(): Pair<Dp, Dp> {
    val view = LocalView.current
    val density = LocalDensity.current
    val dialogNavBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dialogImeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()

    val activity = remember(view) { view.context.findHostActivity() }
    val rootInsets = activity?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
    val activityNavBottom = with(density) {
        (rootInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0).toDp()
    }
    val activityImeBottom = with(density) {
        (rootInsets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0).toDp()
    }

    val effectiveNav = if (dialogNavBottom >= activityNavBottom) dialogNavBottom else activityNavBottom
    val effectiveIme = if (dialogImeBottom >= activityImeBottom) dialogImeBottom else activityImeBottom
    return effectiveNav to effectiveIme
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
