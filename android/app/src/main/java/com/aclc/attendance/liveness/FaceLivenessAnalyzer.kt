package com.aclc.attendance.liveness

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

/**
 * Drop-in CameraX analyzer. Feed it into ImageAnalysis.setAnalyzer(executor, this).
 * Calls back with every liveness Result so the UI/activity can react to gestures.
 */
class FaceLivenessAnalyzer(
    private val livenessDetector: LivenessDetector,
    private val onResult: (LivenessDetector.Result?) -> Unit,
    private val onNoFaceDetected: () -> Unit = {}
) : ImageAnalysis.Analyzer {

    private val options = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL) // enables eyes-open, useful for blink liveness later
        .enableTracking()
        .build()

    private val detector = FaceDetection.getClient(options)

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val face = faces.firstOrNull()
                if (face != null) {
                    val result = livenessDetector.onFace(face)
                    onResult(result)
                } else {
                    livenessDetector.onNoFace()
                    onNoFaceDetected()
                    onResult(null)
                }
            }
            .addOnFailureListener {
                // Detection failure on this frame — don't crash the pipeline,
                // just skip this frame and let the next one through.
                onResult(null)
            }
            .addOnCompleteListener {
                // CRITICAL: must close the imageProxy or CameraX stalls the pipeline
                imageProxy.close()
            }
    }

    fun shutdown() {
        detector.close()
    }
}
