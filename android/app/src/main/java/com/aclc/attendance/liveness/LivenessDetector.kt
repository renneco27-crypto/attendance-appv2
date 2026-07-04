package com.aclc.attendance.liveness

import com.google.mlkit.vision.face.Face
import kotlin.math.abs

/**
 * Tracks head pose over a rolling window of frames and detects deliberate
 * nod / turn gestures using ML Kit's Euler angles instead of pixel-color math.
 *
 * headEulerAngleX = pitch (nod axis)   -> positive = face tilted up
 * headEulerAngleY = yaw   (turn axis)  -> positive = face turned toward viewer's right
 * headEulerAngleZ = roll  (tilt axis)  -> not used here, but available if needed
 *
 * This is a straight upgrade of the browser debug tool's topY/centroidX
 * range+reversal logic, just fed with clean geometry instead of skin-blob
 * bounding boxes, so it doesn't degrade in shadow/profile the way color
 * segmentation did.
 */
class LivenessDetector(
    private val windowSize: Int = 20,          // ~0.6-1s at typical analysis rates
    private val nodRangeThreshold: Float = 12f, // degrees; tune from real test data
    private val turnRangeThreshold: Float = 15f // degrees; tune from real test data
) {
    enum class Gesture { NONE, NOD, TURN_LEFT, TURN_RIGHT }

    data class Result(
        val gesture: Gesture,
        val pitch: Float,
        val yaw: Float,
        val pitchRange: Float,
        val yawRange: Float
    )

    private val pitchHistory = ArrayDeque<Float>()
    private val yawHistory = ArrayDeque<Float>()

    /** Call once per analyzed frame with the detected Face. */
    fun onFace(face: Face): Result {
        val pitch = face.headEulerAngleX
        val yaw = face.headEulerAngleY

        pushBounded(pitchHistory, pitch)
        pushBounded(yawHistory, yaw)

        val pitchRange = range(pitchHistory)
        val yawRange = range(yawHistory)

        val gesture = when {
            isNod(pitchRange) -> Gesture.NOD
            isTurn(yawRange) -> if (yaw > 0) Gesture.TURN_RIGHT else Gesture.TURN_LEFT
            else -> Gesture.NONE
        }

        return Result(gesture, pitch, yaw, pitchRange, yawRange)
    }

    /** Call when no face was detected this frame, to avoid stale history driving false positives. */
    fun onNoFace() {
        // Don't inject a fake reading; a short gap is fine, but if it persists,
        // the caller should probably reset() and restart the challenge.
    }

    fun reset() {
        pitchHistory.clear()
        yawHistory.clear()
    }

    // --- internals ---

    private fun pushBounded(deque: ArrayDeque<Float>, value: Float) {
        deque.addLast(value)
        if (deque.size > windowSize) deque.removeFirst()
    }

    private fun range(deque: ArrayDeque<Float>): Float {
        if (deque.isEmpty()) return 0f
        return (deque.maxOrNull()!! - deque.minOrNull()!!)
    }

    private fun isNod(pitchRange: Float): Boolean {
        if (pitchHistory.size < windowSize / 2) return false
        if (pitchRange <= nodRangeThreshold) return false
        return hasReversal(pitchHistory)
    }

    private fun isTurn(yawRange: Float): Boolean {
        if (yawHistory.size < windowSize / 2) return false
        return yawRange > turnRangeThreshold
    }

    /**
     * Requires the signal to actually go one way then reverse (e.g. chin down
     * then back up), not just drift monotonically in one direction — same
     * anti-false-positive check used in the browser debug tool, to reject
     * someone slowly leaning toward/away from the camera.
     */
    private fun hasReversal(deque: ArrayDeque<Float>): Boolean {
        val values = deque.toList()
        if (values.size < 6) return false
        val mid = values.size / 2
        val firstTrend = values[mid] - values.first()
        val secondTrend = values.last() - values[mid]
        return firstTrend * secondTrend < 0 && abs(firstTrend) > 1f && abs(secondTrend) > 1f
    }
}
