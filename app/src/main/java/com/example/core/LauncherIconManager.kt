package com.example.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Dynamically toggles the launcher app icon between Green (idle / all sessions closed)
 * and Red (active session open, stays red while minimized), matching the Calendar app
 * activity-alias pattern.
 *
 * NOTE: Because Gradle expands manifest relative names against `namespace` ("com.example")
 * rather than `applicationId`, the alias class names use "com.example.LauncherGreen" /
 * "com.example.LauncherRed".
 */
object LauncherIconManager {

    private const val PREFS_NAME = "terminal_pro_launcher_state"
    private const val KEY_ACTIVE_RED = "active_red"

    private const val ALIAS_GREEN = "com.example.LauncherGreen"
    private const val ALIAS_RED = "com.example.LauncherRed"

    private fun greenComponent(context: Context) = ComponentName(context.packageName, ALIAS_GREEN)
    private fun redComponent(context: Context) = ComponentName(context.packageName, ALIAS_RED)

    fun isRedActive(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ACTIVE_RED, false)
    }

    /**
     * Marks the session as active and switches the launcher icon to RED.
     * Enables the Red alias first, then disables the Green alias so there is always
     * an enabled LAUNCHER component.
     */
    fun switchToRed(context: Context) {
        val app = context.applicationContext
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACTIVE_RED, true)
            .apply()

        applyAliasState(app, enableRed = true)
    }

    /**
     * Marks the session as closed and restores the default GREEN launcher icon.
     */
    fun switchToGreen(context: Context) {
        val app = context.applicationContext
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACTIVE_RED, false)
            .apply()

        applyAliasState(app, enableRed = false)
    }

    /**
     * Re-asserts the persisted icon state on app backgrounding (`onStop`) so that
     * minimizing the app always shows the RED icon when sessions are open, and
     * shows the GREEN icon after closing all sessions and exiting.
     */
    fun syncFromState(context: Context) {
        val app = context.applicationContext
        applyAliasState(app, enableRed = isRedActive(app))
    }

    private fun applyAliasState(context: Context, enableRed: Boolean) {
        val pm = context.packageManager
        val green = greenComponent(context)
        val red = redComponent(context)

        val currentGreen = pm.getComponentEnabledSetting(green)
        val currentRed = pm.getComponentEnabledSetting(red)

        val greenTarget = if (enableRed) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        val redTarget = if (enableRed) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }

        // Enable target component BEFORE disabling current one to keep launcher intact.
        try {
            if (enableRed) {
                if (currentRed != redTarget) {
                    pm.setComponentEnabledSetting(red, redTarget, PackageManager.DONT_KILL_APP)
                }
                if (currentGreen != greenTarget) {
                    pm.setComponentEnabledSetting(green, greenTarget, PackageManager.DONT_KILL_APP)
                }
            } else {
                if (currentGreen != greenTarget) {
                    pm.setComponentEnabledSetting(green, greenTarget, PackageManager.DONT_KILL_APP)
                }
                if (currentRed != redTarget) {
                    pm.setComponentEnabledSetting(red, redTarget, PackageManager.DONT_KILL_APP)
                }
            }
        } catch (_: Throwable) {
            // Best effort — avoid crashing on exotic OEM package managers
        }
    }
}
