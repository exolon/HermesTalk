package org.hermestalk.aac.ui.state

import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat

/**
 * Ensures full-screen Compose [androidx.compose.ui.window.Dialog] windows span MATCH_PARENT
 * edge-to-edge with short-edge display cutout support and explicitly re-dispatches system
 * WindowInsets so `statusBars`, `displayCutout`, and `navigationBars` report accurate bounds (T65).
 */
@Composable
fun EdgeToEdgeDialogWindowEffect() {
    val view = LocalView.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    SideEffect {
        dialogWindow?.let { window ->
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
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
