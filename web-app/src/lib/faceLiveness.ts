import { FaceLandmarker, FilesetResolver } from '@mediapipe/tasks-vision'

const YAW_THRESHOLD_DEG = 15
const PITCH_THRESHOLD_DEG = 10
const HOLD_FRAMES_REQUIRED = 3
const GESTURE_TIMEOUT_MS = 15000
const NO_FACE_FRAMES_TO_CONFIRM_ABSENT = 5

const GESTURE_SEQUENCE = ['up', 'down', 'left', 'right'] as const
export type Gesture = typeof GESTURE_SEQUENCE[number]

interface FaceLivenessCheckerOptions {
  videoElement: HTMLVideoElement
  onFacePresenceChange: (present: boolean) => void
  onLivenessProgress: (step: number, total: number, nextGesture: Gesture) => void
  onLivenessSuccess: () => void
  onLivenessTimeout: () => void
  gestureSequence?: Gesture[]
}

export class FaceLivenessChecker {
  private video: HTMLVideoElement
  private onFacePresenceChange: (present: boolean) => void
  private onLivenessProgress: (step: number, total: number, nextGesture: Gesture) => void
  private onLivenessSuccess: () => void
  private onLivenessTimeout: () => void
  private gestureSequence: Gesture[]
  private faceLandmarker: FaceLandmarker | null = null
  private running = false
  private _facePresent = false
  private _noFaceStreak = 0
  private _gestureIndex = 0
  private _holdCounter = 0
  private _gestureDeadline = 0
  private _livenessComplete = false

  constructor(opts: FaceLivenessCheckerOptions) {
    this.video = opts.videoElement
    this.onFacePresenceChange = opts.onFacePresenceChange
    this.onLivenessProgress = opts.onLivenessProgress
    this.onLivenessSuccess = opts.onLivenessSuccess
    this.onLivenessTimeout = opts.onLivenessTimeout
    this.gestureSequence = opts.gestureSequence ?? [...GESTURE_SEQUENCE]
  }

  async start() {
    const filesetResolver = await FilesetResolver.forVisionTasks(
      'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@latest/wasm'
    )

    this.faceLandmarker = await FaceLandmarker.createFromOptions(filesetResolver, {
      baseOptions: {
        modelAssetPath:
          'https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task',
        delegate: 'GPU',
      },
      outputFacialTransformationMatrixes: true,
      runningMode: 'VIDEO',
      numFaces: 1,
    })

    this._resetLiveness()
    this.running = true
    this._loop()
  }

  stop() {
    this.running = false
    if (this.faceLandmarker) {
      this.faceLandmarker.close()
    }
  }

  private _resetLiveness() {
    this._gestureIndex = 0
    this._holdCounter = 0
    this._livenessComplete = false
    this._gestureDeadline = performance.now() + GESTURE_TIMEOUT_MS
    this.onLivenessProgress(0, this.gestureSequence.length, this.gestureSequence[0])
  }

  private _loop() {
    if (!this.running) return

    const now = performance.now()
    const result = this.faceLandmarker!.detectForVideo(this.video, now)

    const hasFace = result.faceLandmarks && result.faceLandmarks.length > 0

    this._updatePresence(hasFace)

    if (hasFace && !this._livenessComplete) {
      const pose = this._getHeadPose(result.facialTransformationMatrixes![0].data)
      this._evaluateGesture(pose, now)
    }

    if (!this._livenessComplete && now > this._gestureDeadline) {
      this.onLivenessTimeout()
      this._resetLiveness()
    }

    requestAnimationFrame(() => this._loop())
  }

  private _updatePresence(hasFace: boolean) {
    if (hasFace) {
      this._noFaceStreak = 0
      if (!this._facePresent) {
        this._facePresent = true
        this.onFacePresenceChange(true)
      }
    } else {
      this._noFaceStreak++
      if (this._facePresent && this._noFaceStreak >= NO_FACE_FRAMES_TO_CONFIRM_ABSENT) {
        this._facePresent = false
        this.onFacePresenceChange(false)
        this._resetLiveness()
      }
    }
  }

  private _getHeadPose(m: Float32Array | number[]) {
    const r11 = m[0], r21 = m[1], r31 = m[2]
    const r32 = m[6], r33 = m[10]

    const pitch = Math.atan2(-r31, Math.sqrt(r32 * r32 + r33 * r33)) * (180 / Math.PI)
    const yaw = Math.atan2(r21, r11) * (180 / Math.PI)

    return { yaw, pitch }
  }

  private _evaluateGesture(pose: { yaw: number; pitch: number }, now: number) {
    const target = this.gestureSequence[this._gestureIndex]
    let matched = false

    switch (target) {
      case 'left':
        matched = pose.yaw > YAW_THRESHOLD_DEG
        break
      case 'right':
        matched = pose.yaw < -YAW_THRESHOLD_DEG
        break
      case 'up':
        matched = pose.pitch > PITCH_THRESHOLD_DEG
        break
      case 'down':
        matched = pose.pitch < -PITCH_THRESHOLD_DEG
        break
    }

    if (matched) {
      this._holdCounter++
      if (this._holdCounter >= HOLD_FRAMES_REQUIRED) {
        this._gestureIndex++
        this._holdCounter = 0
        this._gestureDeadline = now + GESTURE_TIMEOUT_MS

        if (this._gestureIndex >= this.gestureSequence.length) {
          this._livenessComplete = true
          this.onLivenessSuccess()
        } else {
          this.onLivenessProgress(
            this._gestureIndex,
            this.gestureSequence.length,
            this.gestureSequence[this._gestureIndex]
          )
        }
      }
    } else {
      this._holdCounter = 0
    }
  }
}
