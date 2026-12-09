package org.hermestalk.aac.ui.state

import android.app.Activity
import android.app.ActivityManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

data class LockdownStatus(
    val isScreenPinned: Boolean = false,
    val isHomeAliasEnabled: Boolean = false,
    val isDefaultHomeApp: Boolean = false
) {
    val showExitHomeMode: Boolean
        get() = HomeLauncherPolicy.shouldShowExitHomeMode(isHomeAliasEnabled, isDefaultHomeApp)
}

/**
 * Pure policy for Dedicated AAC Home / Launcher Mode component state transitions (F48).
 * `.HomeLauncherAlias` MUST default disabled (`COMPONENT_ENABLED_STATE_DEFAULT` -> false in Manifest).
 */
object HomeLauncherPolicy {
    const val HOME_LAUNCHER_ALIAS_CLASS = "org.hermestalk.aac.HomeLauncherAlias"

    fun isAliasEnabledState(componentEnabledSetting: Int): Boolean =
        componentEnabledSetting == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun shouldShowExitHomeMode(isAliasEnabled: Boolean, isDefaultHomeApp: Boolean): Boolean =
        isAliasEnabled || isDefaultHomeApp

    fun nextComponentStateForEnable(enable: Boolean): Int =
        if (enable) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
}

/**
 * Manages optional Android Screen Pinning (`startLockTask`/`stopLockTask`) and
 * Dedicated AAC Home Mode (`.HomeLauncherAlias` + `ROLE_HOME` / `ACTION_HOME_SETTINGS`) (F48).
 */
object DeviceLockdownManager {

    fun queryStatus(context: Context): LockdownStatus {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val pinned = runCatching {
            am != null && am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        }.getOrDefault(false)

        val aliasComponent = ComponentName(context.packageName, HomeLauncherPolicy.HOME_LAUNCHER_ALIAS_CLASS)
        val setting = runCatching {
            context.packageManager.getComponentEnabledSetting(aliasComponent)
        }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        val aliasEnabled = HomeLauncherPolicy.isAliasEnabledState(setting)

        val defaultHome = isDefaultHomeApp(context)
        return LockdownStatus(
            isScreenPinned = pinned,
            isHomeAliasEnabled = aliasEnabled,
            isDefaultHomeApp = defaultHome
        )
    }

    fun toggleScreenPinning(activity: Activity): LockdownStatus {
        val current = queryStatus(activity)
        runCatching {
            if (current.isScreenPinned) {
                activity.stopLockTask()
            } else {
                activity.startLockTask()
            }
        }
        return queryStatus(activity)
    }

    fun setHomeAliasEnabled(context: Context, enabled: Boolean) {
        val aliasComponent = ComponentName(context.packageName, HomeLauncherPolicy.HOME_LAUNCHER_ALIAS_CLASS)
        val nextState = HomeLauncherPolicy.nextComponentStateForEnable(enabled)
        runCatching {
            context.packageManager.setComponentEnabledSetting(
                aliasComponent,
                nextState,
                PackageManager.DONT_KILL_APP
            )
        }
    }

    /**
     * Enables `.HomeLauncherAlias` and returns the platform intent to prompt Default Home selection
     * (`RoleManager.ROLE_HOME` on API 29+, falling back cleanly to `Settings.ACTION_HOME_SETTINGS`).
     */
    fun prepareEnableHomeModeIntent(context: Context): Intent {
        setHomeAliasEnabled(context, enabled = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }
        }
        return Intent(Settings.ACTION_HOME_SETTINGS)
    }

    fun homeSettingsIntent(): Intent = Intent(Settings.ACTION_HOME_SETTINGS)

    private fun isDefaultHomeApp(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return runCatching { roleManager.isRoleHeld(RoleManager.ROLE_HOME) }.getOrDefault(false)
            }
        }
        return runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            resolved?.activityInfo?.packageName == context.packageName
        }.getOrDefault(false)
    }
}
