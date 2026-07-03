package com.aclc.attendance.security

import android.content.Context

data class SecurityResult(
    val isDeveloperOptionsEnabled: Boolean,
    val isUsbDebuggingEnabled: Boolean,
    val isMockLocationEnabled: Boolean,
    val isRooted: Boolean
) {
    val hasIssues: Boolean
        get() = isDeveloperOptionsEnabled || isUsbDebuggingEnabled || isMockLocationEnabled || isRooted

    val isBlocking: Boolean
        get() = isDeveloperOptionsEnabled
}

object SecurityManager {

    fun checkAll(context: Context): SecurityResult {
        val cr = context.contentResolver
        return SecurityResult(
            isDeveloperOptionsEnabled = DeveloperOptionsChecker.isDeveloperOptionsEnabled(cr),
            isUsbDebuggingEnabled = DeveloperOptionsChecker.isUsbDebuggingEnabled(cr),
            isMockLocationEnabled = DeveloperOptionsChecker.isMockLocationEnabled(cr),
            isRooted = RootDetector.isRooted(context)
        )
    }
}
