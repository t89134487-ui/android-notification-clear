package com.example.noclearapp

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Log

object AppHelper {
    private const val TAG = "AppHelper"

    fun loadUserInstalledApps(context: Context): List<AppItem> {
        val pm = context.packageManager
        val prefs = context.getSharedPreferences(
            AutoClearNotificationListenerService.PREFS_NAME,
            Context.MODE_PRIVATE
        )

        // Query all installed applications
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val userApps = ArrayList<AppItem>()

        for (appInfo in apps) {
            // Filter to include user installed apps only:
            // - FLAG_SYSTEM indicates a system app.
            // - FLAG_UPDATED_SYSTEM_APP indicates a system app that was updated by the user (usually we exclude it as well, or we can treat it as system).
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

            // We only want non-system apps (i.e. user installed)
            if (!isSystem && !isUpdatedSystem) {
                try {
                    val appName = appInfo.loadLabel(pm).toString()
                    val packageName = appInfo.packageName
                    val icon = appInfo.loadIcon(pm)

                    val isEnabled = prefs.getBoolean(
                        "${AutoClearNotificationListenerService.PREF_ENABLED_PREFIX}$packageName",
                        false
                    )
                    val delay = prefs.getFloat(
                        "${AutoClearNotificationListenerService.PREF_DELAY_PREFIX}$packageName",
                        AutoClearNotificationListenerService.DEFAULT_DELAY_MINUTES
                    )

                    userApps.add(
                        AppItem(
                            packageName = packageName,
                            appName = appName,
                            isEnabled = isEnabled,
                            delayMinutes = delay,
                            icon = icon
                        )
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading app info for package: ${appInfo.packageName}", e)
                }
            }
        }

        // Sort applications alphabetically by app name
        return userApps.sortedBy { it.appName.lowercase() }
    }

    fun saveAppEnabled(context: Context, packageName: String, enabled: Boolean) {
        val prefs = context.getSharedPreferences(
            AutoClearNotificationListenerService.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit()
            .putBoolean("${AutoClearNotificationListenerService.PREF_ENABLED_PREFIX}$packageName", enabled)
            .apply()
    }

    fun saveAppDelay(context: Context, packageName: String, delay: Float) {
        val prefs = context.getSharedPreferences(
            AutoClearNotificationListenerService.PREFS_NAME,
            Context.MODE_PRIVATE
        )
        prefs.edit()
            .putFloat("${AutoClearNotificationListenerService.PREF_DELAY_PREFIX}$packageName", delay)
            .apply()
    }
}
