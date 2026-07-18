package com.example.noclearapp

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class AutoClearNotificationListenerService : NotificationListenerService() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    companion object {
        private const val TAG = "NoClearService"
        const val PREFS_NAME = "NoClearAppPrefs"
        const val PREF_ENABLED_PREFIX = "enabled_"
        const val PREF_DELAY_PREFIX = "delay_"
        const val DEFAULT_DELAY_MINUTES = 1.0f
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Notification Listener Service Created")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "Notification Listener Service Destroyed")
        serviceJob.cancel()
        activeJobs.clear()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        val packageName = sbn.packageName
        val key = sbn.key
        val isOngoing = sbn.isOngoing

        Log.d(TAG, "onNotificationPosted: package=$packageName, key=$key, isOngoing=$isOngoing")

        // 1. Persistent / ongoing notifications should NOT be cleared.
        if (isOngoing) {
            Log.d(TAG, "Skipping persistent/ongoing notification: key=$key")
            return
        }

        // 2. Check if this package is enabled for auto-clearing
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean("$PREF_ENABLED_PREFIX$packageName", false)
        if (!isEnabled) {
            Log.d(TAG, "App $packageName is not enabled for auto-clear.")
            return
        }

        // 3. Get the custom delay (in minutes)
        val delayMinutes = prefs.getFloat("$PREF_DELAY_PREFIX$packageName", DEFAULT_DELAY_MINUTES)
        Log.d(TAG, "Scheduling auto-clear for key=$key in $delayMinutes minutes")

        // 4. Cancel any existing job for the exact same key to prevent duplicate timers
        activeJobs[key]?.cancel()

        // 5. Start a new coroutine for this notification
        val delayMillis = (delayMinutes * 60_000L).toLong()
        if (delayMillis <= 0L) {
            // Immediate clear if delay is 0 or negative
            try {
                cancelNotification(key)
                Log.d(TAG, "Cleared notification immediately: key=$key")
            } catch (e: Exception) {
                Log.e(TAG, "Error clearing notification immediately: key=$key", e)
            }
            return
        }

        val job = serviceScope.launch {
            try {
                delay(delayMillis)
                cancelNotification(key)
                Log.d(TAG, "Auto-cleared notification after $delayMinutes minutes: key=$key")
            } catch (e: Exception) {
                Log.d(TAG, "Notification job for key=$key was cancelled or failed: ${e.message}")
            } finally {
                activeJobs.remove(key)
            }
        }
        activeJobs[key] = job
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val key = sbn.key
        // If a notification was already removed manually by the user, cancel our scheduled timer
        val job = activeJobs.remove(key)
        if (job != null) {
            Log.d(TAG, "Notification removed manually; cancelled scheduled auto-clear for key=$key")
            job.cancel()
        }
    }
}
