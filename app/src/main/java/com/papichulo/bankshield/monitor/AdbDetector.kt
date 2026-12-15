package com.papichulo.bankshield.monitor

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * Event-driven observer for USB Debugging (ADB) activation.
 */
class AdbDetector(
    context: Context,
    private val onChanged: (Boolean) -> Unit
) {
    private val resolver = context.contentResolver
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            onChanged(isAdbEnabled())
        }
    }

    fun start() {
        val uri = Settings.Global.getUriFor(Settings.Global.ADB_ENABLED)
        if (uri != null) {
            resolver.registerContentObserver(uri, false, observer)
        }
        onChanged(isAdbEnabled())
    }

    fun stop() {
        resolver.unregisterContentObserver(observer)
    }

    fun isAdbEnabled(): Boolean {
        return try {
            Settings.Global.getInt(resolver, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Exception) {
            false
        }
    }
}
