package com.aclc.attendance.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

object RootDetector {

    private val knownRootApps = setOf(
        "com.noshufou.android.su",
        "com.noshufou.android.su.elite",
        "eu.chainfire.supersu",
        "com.koushikdutta.superuser",
        "com.thirdparty.superuser",
        "com.yellowes.su",
        "com.topjohnwu.magisk",
        "io.va.exposed",
        "com.fluffy.lostnetworks",
        "com.kimsu.dictionary",
        "com.saurik.substrate",
        "com.formyoudroid.rootcheck",
        "com.keramidas.TitaniumBackup",
        "com.ramdroid.appquarantine",
        "com.devadvance.rootcloak",
        "com.devadvance.rootcloakplus",
        "com.superuser",
        "com.kingouser.com",
        "com.kingroot.RushKing",
        "com.kingroot.kinguser",
        "com.kingoapp.rootgenius",
        "com.kingroot.RootMaster",
        "com.dianxinos.superuser",
        "com.qihoo.permmgr",
        "com.lbe.security.miui",
        "com.google.android.gms"
    )

    private val suPaths = arrayOf(
        "/data/local/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/sbin/su",
        "/su/bin/su",
        "/system/bin/su",
        "/system/bin/failsafe/su",
        "/system/sd/xbin/su",
        "/system/xbin/su",
        "/system/app/Superuser.apk",
        "/system/app/SuperSU.apk",
        "/system/app/Magisk.apk",
        "/data/data/com.noshufou.android.su",
        "/dev/com.koushikdutta.superuser"
    )

    fun isRooted(context: Context): Boolean {
        return checkRootApps(context) || checkSuBinary() || checkBuildTags()
    }

    private fun checkRootApps(context: Context): Boolean {
        val pm = context.packageManager
        return knownRootApps.any { packageName ->
            try {
                pm.getPackageInfo(packageName, 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    private fun checkSuBinary(): Boolean {
        return suPaths.any { File(it).exists() }
    }

    private fun checkBuildTags(): Boolean {
        val tags = Build.TAGS
        return tags != null && (tags.contains("test-keys") || tags.contains("dev-keys"))
    }
}
