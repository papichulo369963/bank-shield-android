package com.papichulo.bankshield.monitor

data class ForegroundSnapshot(
    val latestPackage: String?,
    val latestClassName: String?,
    val visiblePackages: Set<String>
)

/**
 * Pure Kotlin state machine tracking currently visible applications across
 * ACTIVITY_RESUMED, ACTIVITY_STOPPED, and screen lock/off events.
 * Handles long banking sessions (>5s) and Samsung split-screen / pop-up overlays.
 */
class ForegroundTracker {

    private val activeComponents = LinkedHashMap<String, MutableSet<String>>()
    private var latestPackage: String? = null
    private var latestClassName: String? = null

    @Synchronized
    fun onActivityResumed(packageName: String, className: String?) {
        val key = className ?: DEFAULT_COMPONENT
        val set = activeComponents.getOrPut(packageName) { mutableSetOf() }
        set.add(key)
        latestPackage = packageName
        latestClassName = className
    }

    @Synchronized
    fun onActivityStopped(packageName: String, className: String?) {
        val set = activeComponents[packageName] ?: return
        if (className == null) {
            activeComponents.remove(packageName)
        } else {
            set.remove(className)
            if (set.isEmpty()) {
                activeComponents.remove(packageName)
            }
        }
        if (latestPackage == packageName && packageName !in activeComponents) {
            latestPackage = activeComponents.keys.lastOrNull()
            latestClassName = null
        }
    }

    @Synchronized
    fun onScreenLockedOrOff() {
        activeComponents.clear()
        latestPackage = null
        latestClassName = null
    }

    @Synchronized
    fun snapshot(): ForegroundSnapshot {
        return ForegroundSnapshot(
            latestPackage = latestPackage,
            latestClassName = latestClassName,
            visiblePackages = activeComponents.keys.toSet()
        )
    }

    private companion object {
        const val DEFAULT_COMPONENT = "*"
    }
}
