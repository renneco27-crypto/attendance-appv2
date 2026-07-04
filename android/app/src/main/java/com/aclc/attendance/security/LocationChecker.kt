package com.aclc.attendance.security

import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import kotlin.math.*

data class LocationCheckResult(
    val isGpsEnabled: Boolean,
    val location: Location?,
    val distanceFromCampus: Double,
    val isWithinCampus: Boolean?,
    val errorType: LocationError?
)

enum class LocationError {
    GPS_DISABLED, PERMISSION_DENIED, FIX_FAILED, OUTSIDE_CAMPUS
}

object LocationChecker {

    const val CAMPUS_LAT = 11.021893
    const val CAMPUS_LNG = 124.587584
    const val CAMPUS_RADIUS_METERS = 300.0
    private const val LOCATION_TIMEOUT_MS = 8000L

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
               lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    fun hasLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getLastKnownLocation(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        try {
            for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                val loc = lm.getLastKnownLocation(provider)
                if (loc != null && (best == null || loc.accuracy < best.accuracy)) {
                    best = loc
                }
            }
        } catch (_: SecurityException) {}
        return best
    }

    fun requestLocationFix(
        context: Context,
        timeoutMs: Long = LOCATION_TIMEOUT_MS,
        onResult: (Location?) -> Unit
    ) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val handler = Handler(Looper.getMainLooper())

        if (!hasLocationPermission(context)) {
            onResult(null)
            return
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                lm.removeUpdates(this)
                handler.removeCallbacksAndMessages(null)
                onResult(location)
            }
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        handler.postDelayed({
            lm.removeUpdates(listener)
            onResult(null)
        }, timeoutMs)

        try {
            lm.requestSingleUpdate(LocationManager.GPS_PROVIDER, listener, Looper.getMainLooper())
        } catch (e: Exception) {
            lm.removeUpdates(listener)
            handler.removeCallbacksAndMessages(null)
            onResult(null)
        }
    }

    fun haversineDistance(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val R = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return R * 2 * atan2(sqrt(a), sqrt(1 - a))
    }
}
