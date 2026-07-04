package com.aclc.attendance.security

import android.content.Context

data class SecurityResult(
    val isDeveloperOptionsEnabled: Boolean
) {
    val hasIssues: Boolean get() = isDeveloperOptionsEnabled
    val isBlocking: Boolean get() = isDeveloperOptionsEnabled
}

object SecurityManager {

    fun checkAll(context: Context): SecurityResult {
        return SecurityResult(
            isDeveloperOptionsEnabled = DeveloperOptionsChecker.isDeveloperOptionsEnabled(context.contentResolver)
        )
    }
}
