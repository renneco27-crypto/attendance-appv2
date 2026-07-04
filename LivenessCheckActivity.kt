package com.yourapp.liveness

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Example activity: presents a random challenge ("nod" or "turn"), streams
 * camera frames through ML Kit, and reports pass/fail. Swap the UI calls
 * (setPromptText, onChallengePassed, etc.) for whatever your app's actual
 * views/ViewModel look like — the camera + detection wiring is the reusable part.
 */
class LivenessCheckActivity : AppCompatActivity() {

    private lateinit var cameraExecutor: ExecutorService
    private lateinit var analyzer: FaceLivenessAnalyzer
    private val livenessDetector = LivenessDetector()

    private var currentChallenge: LivenessDetector.Gesture = LivenessDetector.Gesture.NONE
    private var challengePassed = false

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else onCameraPermissionDenied()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // setContentView(R.layout.activity_liveness_check) -- wire up your actual layout

        cameraExecutor = Executors.newSingleThreadExecutor()

        currentChallenge = pickRandomChallenge()
        setPromptText(currentChallenge)

        if (hasCameraPermission()) {
            startCamera()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun pickRandomChallenge(): LivenessDetector.Gesture {
        // Only offering gestures the detector can reliably tell apart.
        // TURN_LEFT / TURN_RIGHT collapse to one "turn" prompt at the UI level
        // if you don't need to enforce a specific direction.
        return listOf(LivenessDetector.Gesture.NOD, LivenessDetector.Gesture.TURN_LEFT, LivenessDetector.Gesture.TURN_RIGHT)
            .random()
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build()
            // preview.setSurfaceProvider(viewFinder.surfaceProvider) -- bind to your PreviewView

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            analyzer = FaceLivenessAnalyzer(
                livenessDetector = livenessDetector,
                onResult = { result -> handleResult(result) },
                onNoFaceDetected = { onNoFaceInFrame() }
            )
            imageAnalysis.setAnalyzer(cameraExecutor, analyzer)

            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this, cameraSelector, preview, imageAnalysis
                )
            } catch (e: Exception) {
                onCameraBindFailed(e)
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun handleResult(result: LivenessDetector.Result?) {
        result ?: return
        if (challengePassed) return

        val matched = when (currentChallenge) {
            LivenessDetector.Gesture.NOD -> result.gesture == LivenessDetector.Gesture.NOD
            LivenessDetector.Gesture.TURN_LEFT -> result.gesture == LivenessDetector.Gesture.TURN_LEFT
            LivenessDetector.Gesture.TURN_RIGHT -> result.gesture == LivenessDetector.Gesture.TURN_RIGHT
            LivenessDetector.Gesture.NONE -> false
        }

        if (matched) {
            challengePassed = true
            onChallengePassed(currentChallenge)
        }

        // Optional: surface live debug numbers during development
        // logDebug("pitch=${result.pitch} yaw=${result.yaw} pitchRange=${result.pitchRange} yawRange=${result.yawRange}")
    }

    // --- Hook these up to your actual UI / navigation / backend call ---

    private fun setPromptText(gesture: LivenessDetector.Gesture) {
        val text = when (gesture) {
            LivenessDetector.Gesture.NOD -> "Please nod your head"
            LivenessDetector.Gesture.TURN_LEFT -> "Please turn your head left"
            LivenessDetector.Gesture.TURN_RIGHT -> "Please turn your head right"
            LivenessDetector.Gesture.NONE -> ""
        }
        // promptTextView.text = text
    }

    private fun onChallengePassed(gesture: LivenessDetector.Gesture) {
        // e.g. navigate to next screen, call your backend to mark session verified, etc.
        // Report to your server: verification result, timestamp, session id — NOT raw frames,
        // since the check now happens fully on-device.
    }

    private fun onNoFaceInFrame() {
        // e.g. show "Center your face in the frame" hint
    }

    private fun onCameraPermissionDenied() {
        // e.g. show rationale / disable the flow
    }

    private fun onCameraBindFailed(e: Exception) {
        // e.g. log and show a generic camera error
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::analyzer.isInitialized) analyzer.shutdown()
        cameraExecutor.shutdown()
    }
}
