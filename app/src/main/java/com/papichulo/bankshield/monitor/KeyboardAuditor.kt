package com.papichulo.bankshield.monitor

import android.content.Context
import android.content.pm.ApplicationInfo
import android.view.inputmethod.InputMethodManager

/**
 * Audits enabled Input Methods (keyboards) to flag unauthorized third-party keyboards (potential keyloggers).
 */
object KeyboardAuditor {

    fun findSuspiciousKeyboards(
        context: Context,
        whitelist: Set<String>
    ): List<String> {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return emptyList()
        val enabled = imm.enabledInputMethodList ?: return emptyList()

        return enabled.mapNotNull { imi ->
            val pkg = imi.packageName
            if (pkg in whitelist || isSystemKeyboard(context, pkg)) null else pkg
        }.distinct()
    }

    private fun isSystemKeyboard(context: Context, packageName: String): Boolean {
        return try {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } catch (_: Exception) {
            false
        }
    }
}
