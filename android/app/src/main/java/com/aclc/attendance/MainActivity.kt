package com.aclc.attendance

import android.app.Dialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.getcapacitor.BridgeActivity
import com.aclc.attendance.security.LocationChecker
import com.aclc.attendance.security.LocationError
import com.aclc.attendance.security.SecurityManager
import com.aclc.attendance.ui.createBlockingWarningDialog
import com.aclc.attendance.ui.createLocationWarningDialog

import android.graphics.BitmapFactory
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.aclc.attendance.liveness.LivenessDetector

class MainActivity : BridgeActivity() {

    private var activeDialog: Dialog? = null

    private val livenessDetector = LivenessDetector()
    private val faceDetectorOptions = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
        .enableTracking()
        .build()
    private val faceDetector = FaceDetection.getClient(faceDetectorOptions)

    private inner class NativeBridge {
        @JavascriptInterface
        fun checkDeveloperOptions() {
            try {
                val cr = contentResolver
                val devEnabled = Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)
                val js = "window.dispatchEvent(new CustomEvent('nativeBridgeMessage', { detail: { type: 'DEVELOPER_OPTIONS_RESULT', isEnabled: ${devEnabled == 1} } }))"
                runOnUiThread {
                    val wv = bridge.webView as? WebView
                    wv?.evaluateJavascript(js, null)
                }
            } catch (e: Exception) {
                val wv = bridge.webView as? WebView
                wv?.evaluateJavascript("window.dispatchEvent(new CustomEvent('nativeBridgeMessage', { detail: { type: 'DEVELOPER_OPTIONS_RESULT', isEnabled: false } }))", null)
            }
        }

        @JavascriptInterface
        fun startLivenessCheck() {
            livenessDetector.reset()
        }

        @JavascriptInterface
        fun analyzeFrame(base64Frame: String) {
            try {
                val decodedString = Base64.decode(base64Frame, Base64.DEFAULT)
                val bitmap = BitmapFactory.decodeByteArray(decodedString, 0, decodedString.size)
                if (bitmap == null) {
                    sendAnalysisResult(null, "Invalid image frame")
                    return
                }
                val inputImage = InputImage.fromBitmap(bitmap, 0)
                faceDetector.process(inputImage)
                    .addOnSuccessListener { faces ->
                        val face = faces.firstOrNull()
                        if (face != null) {
                            val result = livenessDetector.onFace(face)
                            sendAnalysisResult(result, null)
                        } else {
                            livenessDetector.onNoFace()
                            sendAnalysisResult(null, "No face detected")
                        }
                    }
                    .addOnFailureListener { e ->
                        sendAnalysisResult(null, e.message ?: "Detection failed")
                    }
            } catch (e: Exception) {
                sendAnalysisResult(null, e.message ?: "Parsing failed")
            }
        }

        private fun sendAnalysisResult(result: LivenessDetector.Result?, error: String?) {
            val hasResult = result != null
            val gesture = result?.gesture?.name ?: "NONE"
            val pitch = result?.pitch ?: 0f
            val yaw = result?.yaw ?: 0f
            val pitchRange = result?.pitchRange ?: 0f
            val yawRange = result?.yawRange ?: 0f
            val errStr = error ?: ""

            val js = "window.dispatchEvent(new CustomEvent('nativeBridgeMessage', { detail: { " +
                    "type: 'FRAME_ANALYSIS_RESULT', " +
                    "success: $hasResult, " +
                    "gesture: '$gesture', " +
                    "pitch: $pitch, " +
                    "yaw: $yaw, " +
                    "pitchRange: $pitchRange, " +
                    "yawRange: $yawRange, " +
                    "error: '$errStr' } }))"
            runOnUiThread {
                val wv = bridge.webView as? WebView
                wv?.evaluateJavascript(js, null)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        try {
            bridge.webView.addJavascriptInterface(NativeBridge(), "nativeBridge")
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to add JS bridge", e)
        }

        Handler(Looper.getMainLooper()).postDelayed({
            try {
                val secResult = SecurityManager.checkAll(this@MainActivity)
                if (secResult.isBlocking) {
                    showDevOptionsDialog()
                    return@postDelayed
                }
                runLocationChecks()
            } catch (e: Exception) {
                Log.e("MainActivity", "Initial security check failed", e)
            }
        }, 500)
    }

    private fun showDevOptionsDialog() {
        activeDialog?.dismiss()
        val dialog = createBlockingWarningDialog(
            context = this@MainActivity,
            result = SecurityManager.checkAll(this@MainActivity),
            onCheckAgain = {
                val newResult = SecurityManager.checkAll(this@MainActivity)
                if (!newResult.isBlocking) {
                    Handler(Looper.getMainLooper()).post { runLocationChecks() }
                    true
                } else false
            }
        )
        activeDialog = dialog
        dialog.show()
    }

    private fun runLocationChecks() {
        try {
            if (!LocationChecker.hasLocationPermission(this@MainActivity)) {
                showLocationDialog(LocationError.PERMISSION_DENIED, 0.0)
                return
            }

            if (!LocationChecker.isLocationEnabled(this@MainActivity)) {
                showLocationDialog(LocationError.GPS_DISABLED, 0.0)
                return
            }

            val lastLoc = LocationChecker.getLastKnownLocation(this@MainActivity)
            if (lastLoc != null) {
                checkCampusProximity(lastLoc)
                return
            }

            LocationChecker.requestLocationFix(this@MainActivity, onResult = { location ->
                if (location != null) {
                    checkCampusProximity(location)
                } else {
                    showLocationDialog(LocationError.FIX_FAILED, 0.0)
                }
            })
        } catch (e: Exception) {
            Log.e("MainActivity", "Location check failed", e)
        }
    }

    private fun checkCampusProximity(location: android.location.Location) {
        val distance = LocationChecker.haversineDistance(
            location.latitude, location.longitude,
            LocationChecker.CAMPUS_LAT, LocationChecker.CAMPUS_LNG
        )
        if (distance > LocationChecker.CAMPUS_RADIUS_METERS) {
            showLocationDialog(LocationError.OUTSIDE_CAMPUS, distance)
        }
    }

    private fun showLocationDialog(errorType: LocationError, distance: Double) {
        activeDialog?.dismiss()
        val dialog = createLocationWarningDialog(
            context = this@MainActivity,
            errorType = errorType,
            distanceMeters = distance,
            onCheckAgain = {
                when (errorType) {
                    LocationError.PERMISSION_DENIED -> {
                        if (LocationChecker.hasLocationPermission(this@MainActivity)) {
                            Handler(Looper.getMainLooper()).post {
                                activeDialog?.dismiss()
                                activeDialog = null
                                runLocationChecks()
                            }
                            true
                        } else false
                    }
                    LocationError.GPS_DISABLED -> {
                        if (LocationChecker.isLocationEnabled(this@MainActivity)) {
                            Handler(Looper.getMainLooper()).post {
                                activeDialog?.dismiss()
                                activeDialog = null
                                runLocationChecks()
                            }
                            true
                        } else false
                    }
                    LocationError.FIX_FAILED, LocationError.OUTSIDE_CAMPUS -> {
                        Handler(Looper.getMainLooper()).post {
                            activeDialog?.dismiss()
                            activeDialog = null
                            runLocationChecks()
                        }
                        true
                    }
                }
            }
        )
        activeDialog = dialog
        dialog.show()
    }
}
