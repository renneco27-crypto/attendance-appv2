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

    fun isUsbDebuggingEnabled(contentResolver: ContentResolver): Boolean {
        return Settings.Global.getInt(
            contentResolver,
            Settings.Global.ADB_ENABLED,
            0
        ) != 0
    }

    fun isMockLocationEnabled(contentResolver: ContentResolver): Boolean {
        return Settings.Secure.getInt(
            contentResolver,
            Settings.Secure.ALLOW_MOCK_LOCATION,
            0
        ) != 0
    }

    fun isDeviceInDeveloperMode(contentResolver: ContentResolver): Boolean {
        return isDeveloperOptionsEnabled(contentResolver) || isUsbDebuggingEnabled(contentResolver)
    }
}
