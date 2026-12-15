package com.papichulo.bankshield.monitor

import android.content.Context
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
            if (pkg in whitelist || TrustedPackageHelper.isTrustedSystemOrPlatformSigned(context, pkg)) {
                null
            } else {
                pkg
            }
        }.distinct()
    }
}
