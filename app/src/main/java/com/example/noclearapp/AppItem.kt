package com.example.noclearapp

import android.graphics.drawable.Drawable

data class AppItem(
    val packageName: String,
    val appName: String,
    val isEnabled: Boolean,
    val delayMinutes: Float,
    val icon: Drawable? = null
)
