package com.aclc.attendance.security

import android.content.ContentResolver
import android.provider.Settings

object DeveloperOptionsChecker {

    fun isDeveloperOptionsEnabled(contentResolver: ContentResolver): Boolean {
        return Settings.Global.getInt(
            contentResolver,
            Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
            0
        ) != 0
    }
}
