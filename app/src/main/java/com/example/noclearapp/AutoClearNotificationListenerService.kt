package com.example.noclearapp

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.content.Context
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
        const val PREFS_NAME = "NoClearAppPrefs"
        const val PREF_ENABLED_PREFIX = "enabled_"
        const val PREF_DELAY_PREFIX = "delay_"
        const val DEFAULT_DELAY_MINUTES = 1.0f

        // Let MainActivity inspect the connection status
        var isServiceConnected = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        AppLog.log("Service created (onCreate)")
    }

    override fun onDestroy() {
        super.onDestroy()
        AppLog.log("Service destroyed (onDestroy)")
        serviceJob.cancel()
        activeJobs.clear()
        isServiceConnected = false
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isServiceConnected = true
        AppLog.log("Service CONNECTED to Android System (onListenerConnected)")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isServiceConnected = false
        AppLog.log("Service DISCONNECTED from Android System (onListenerDisconnected)")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) {
            AppLog.log("onNotificationPosted: sbn is null")
            return
        }

        val packageName = sbn.packageName
        val key = sbn.key
        val isOngoing = sbn.isOngoing

        AppLog.log("Incoming notification from '$packageName' | key='$key' | isOngoing=$isOngoing")

        // 1. Skip ongoing / persistent notifications
        if (isOngoing) {
            AppLog.log("Skipping ongoing/persistent notification: key='$key'")
            return
        }

        // 2. Read preferences to check if enabled
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean("$PREF_ENABLED_PREFIX$packageName", false)
        if (!isEnabled) {
            AppLog.log("App '$packageName' is NOT enabled for auto-clear. Notification ignored.")
            return
        }

        // 3. Read custom delay
        val delayMinutes = prefs.getFloat("$PREF_DELAY_PREFIX$packageName", DEFAULT_DELAY_MINUTES)
        AppLog.log("App '$packageName' is enabled. Configured delay is $delayMinutes min. Scheduling clear...")

        // 4. Cancel any duplicate timer
        activeJobs[key]?.let {
            AppLog.log("Found existing scheduled clear for key='$key'. Cancelling previous timer.")
            it.cancel()
        }

        val delayMillis = (delayMinutes * 60_000L).toLong()
        if (delayMillis <= 0L) {
            AppLog.log("Delay is 0 or negative. Cancelling notification immediately: key='$key'")
            try {
                cancelNotification(key)
                AppLog.log("Notification cancelled immediately: key='$key'")
            } catch (e: Exception) {
                AppLog.log("ERROR cancelling notification immediately: ${e.message}")
            }
            return
        }

        // 5. Start the timer
        val job = serviceScope.launch {
            try {
                AppLog.log("Timer started: will clear key='$key' in ${delayMillis / 1000.0} seconds")
                delay(delayMillis)
                AppLog.log("Timer finished: calling cancelNotification for key='$key'")
                cancelNotification(key)
                AppLog.log("SUCCESS: Notification cancelled: key='$key'")
            } catch (e: Exception) {
                AppLog.log("Timer cancelled or failed for key='$key': ${e.message}")
            } finally {
                activeJobs.remove(key)
            }
        }
        activeJobs[key] = job
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val key = sbn.key
        activeJobs.remove(key)?.let {
            AppLog.log("Notification key='$key' removed by user. Cancelling scheduled auto-clear timer.")
            it.cancel()
        }
    }
}
