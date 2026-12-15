package com.papichulo.bankshield.monitor

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display

/**
 * Event-driven detector for active VirtualDisplays (remote control, screen mirroring, hidden screen capture).
 */
class VirtualDisplayDetector(
    context: Context,
    private val onChanged: (Boolean) -> Unit
) {
    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val handler = Handler(Looper.getMainLooper())

    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = onChanged(hasActiveVirtualDisplay())
        override fun onDisplayRemoved(displayId: Int) = onChanged(hasActiveVirtualDisplay())
        override fun onDisplayChanged(displayId: Int) = onChanged(hasActiveVirtualDisplay())
    }

    fun start() {
        displayManager?.registerDisplayListener(listener, handler)
        onChanged(hasActiveVirtualDisplay())
    }

    fun stop() {
        displayManager?.unregisterDisplayListener(listener)
    }

    fun hasActiveVirtualDisplay(): Boolean {
        val displays = displayManager?.displays ?: return false
        return displays.any { it.displayId != Display.DEFAULT_DISPLAY }
    }
}
