package com.papichulo.bankshield.monitor

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process

/**
 * Incrementally consumes UsageEvents to maintain an accurate live snapshot of visible apps,
 * even during long sessions (>5s) or split-screen / floating overlay windows.
 */
object ForegroundAppDetector {

    private const val INITIAL_LOOKBACK_MS = 10 * 60 * 1000L
    private const val EVENT_SCREEN_NON_INTERACTIVE = 16
    private const val EVENT_KEYGUARD_SHOWN = 17
    private const val EVENT_ACTIVITY_STOPPED = 23

    private val tracker = ForegroundTracker()
    private var lastEventTimestampMs = 0L
    private val seenAtLastTimestamp = mutableSetOf<String>()

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    @Synchronized
    fun updateAndGetSnapshot(context: Context): ForegroundSnapshot {
        if (isScreenLockedOrOff(context)) {
            tracker.onScreenLockedOrOff()
            lastEventTimestampMs = System.currentTimeMillis()
            seenAtLastTimestamp.clear()
            return tracker.snapshot()
        }

        if (!hasUsageStatsPermission(context)) {
            return ForegroundSnapshot(null, null, emptySet())
        }

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return tracker.snapshot()

        val now = System.currentTimeMillis()
        val queryStart = if (lastEventTimestampMs == 0L) {
            now - INITIAL_LOOKBACK_MS
        } else {
            lastEventTimestampMs
        }

        val events = runCatching { usm.queryEvents(queryStart, now) }.getOrNull()
            ?: return tracker.snapshot()

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val key = "${event.timeStamp}:${event.eventType}:${event.packageName}:${event.className}"
            if (event.timeStamp == lastEventTimestampMs && key in seenAtLastTimestamp) {
                continue
            }
            if (event.timeStamp > lastEventTimestampMs) {
                lastEventTimestampMs = event.timeStamp
                seenAtLastTimestamp.clear()
            }
            seenAtLastTimestamp.add(key)

            val pkg = event.packageName
            val cls = event.className
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> if (pkg != null) {
                    tracker.onActivityResumed(pkg, cls)
                }
                EVENT_ACTIVITY_STOPPED -> if (pkg != null) {
                    tracker.onActivityStopped(pkg, cls)
                }
                @Suppress("DEPRECATION")
                UsageEvents.Event.MOVE_TO_BACKGROUND -> if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && pkg != null) {
                    tracker.onActivityStopped(pkg, cls)
                }
                EVENT_SCREEN_NON_INTERACTIVE, EVENT_KEYGUARD_SHOWN -> {
                    tracker.onScreenLockedOrOff()
                }
            }
        }

        return tracker.snapshot()
    }

    @Synchronized
    fun reset() {
        tracker.onScreenLockedOrOff()
        lastEventTimestampMs = 0L
        seenAtLastTimestamp.clear()
    }

    private fun isScreenLockedOrOff(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return true
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }
}
