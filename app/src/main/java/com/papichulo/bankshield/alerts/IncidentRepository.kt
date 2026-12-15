package com.papichulo.bankshield.alerts

import android.content.Context
import com.papichulo.bankshield.security.EncryptedPrefsProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SecurityIncident(
    val timestampMs: Long,
    val severity: String,
    val title: String,
    val details: String
)

/**
 * Persists the latest 100 security incidents in encrypted local storage.
 */
object IncidentRepository {
    private const val PREFS_NAME = "bank_shield_incidents"
    private const val KEY_LIST = "incidents_json"
    private const val MAX_ITEMS = 100

    @Volatile
    private var initialized = false
    private lateinit var appContext: Context

    private val _incidents = MutableStateFlow<List<SecurityIncident>>(emptyList())
    val incidents: StateFlow<List<SecurityIncident>> = _incidents.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            appContext = context.applicationContext
            _incidents.value = loadFromDisk()
            initialized = true
        }
    }

    @Synchronized
    fun record(severity: String, title: String, details: String) {
        if (!initialized) return
        val item = SecurityIncident(
            timestampMs = System.currentTimeMillis(),
            severity = severity,
            title = title,
            details = details
        )
        val updated = (listOf(item) + _incidents.value).take(MAX_ITEMS)
        _incidents.value = updated
        saveToDisk(updated)
    }

    @Synchronized
    fun clear() {
        if (!initialized) return
        _incidents.value = emptyList()
        EncryptedPrefsProvider.getPrefs(appContext, PREFS_NAME)
            .edit()
            .remove(KEY_LIST)
            .apply()
    }

    private fun loadFromDisk(): List<SecurityIncident> {
        return try {
            val raw = EncryptedPrefsProvider.getPrefs(appContext, PREFS_NAME)
                .getString(KEY_LIST, null) ?: return emptyList()
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        SecurityIncident(
                            timestampMs = obj.optLong("ts", 0L),
                            severity = obj.optString("sev", "INFO"),
                            title = obj.optString("title", ""),
                            details = obj.optString("details", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveToDisk(list: List<SecurityIncident>) {
        val array = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("ts", item.timestampMs)
                put("sev", item.severity)
                put("title", item.title)
                put("details", item.details)
            }
            array.put(obj)
        }
        EncryptedPrefsProvider.getPrefs(appContext, PREFS_NAME)
            .edit()
            .putString(KEY_LIST, array.toString())
            .apply()
    }
}
