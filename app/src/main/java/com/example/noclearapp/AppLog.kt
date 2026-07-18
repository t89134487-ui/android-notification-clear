package com.example.noclearapp

import androidx.compose.runtime.mutableStateListOf
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLog {
    private const val TAG = "AppLog"
    val logs = mutableStateListOf<String>()
    private val dateFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

    // Logging is disabled by default to eliminate runtime costs/overhead
    var isLoggingEnabled = false

    fun log(message: String) {
        if (!isLoggingEnabled) {
            return
        }

        val time = dateFormat.format(Date())
        val formattedMessage = "[$time] $message"
        Log.d(TAG, formattedMessage)

        // Ensure UI updates are posted on the main thread
        Handler(Looper.getMainLooper()).post {
            logs.add(0, formattedMessage) // newest at the top
            // Prevent memory leaks / infinite growth
            while (logs.size > 400) {
                logs.removeAt(logs.size - 1)
            }
        }
    }

    fun clear() {
        logs.clear()
    }
}
