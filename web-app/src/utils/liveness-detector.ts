/**
 * liveness-detector.ts
 *
 * Drop-in native web liveness detection (nod / turn) using MediaPipe Face Landmarker.
 * Fully on-device — no frames sent to any backend.
 *
 * Ported from liveness-detector.js to TypeScript for use with Vite/React.
 * Uses dynamic import from CDN for MediaPipe WASM + model.
 */

// Tuned from real test recordings
const DEFAULT_CONFIG = {
  windowSize: 20,          // rolling frame window (~0.6-1s depending on frame rate)
  nodThresholdDeg: 10,     // pitch range (degrees) required to count as a nod
  turnThresholdDeg: 14,    // yaw range (degrees) required to count as a turn
  minReversalDeg: 1        // minimum swing size on each side of a nod to reject drift/noise
}

export type GestureType = 'none' | 'nod' | 'turn_left' | 'turn_right'

export interface GestureResult {
  gesture: GestureType
  pitch: number
  yaw: number
  pitchRange: number
  yawRange: number
}

export interface LivenessCheckerOptions {
  videoElement: HTMLVideoElement
  onGesture: (result: GestureResult) => void
  onNoFace?: () => void
  onError?: (err: Error) => void
  config?: Partial<typeof DEFAULT_CONFIG>
}

export class LivenessChecker {
  private video: HTMLVideoElement
  private onGesture: (result: GestureResult) => void
  private onNoFace: () => void
  private onError: (err: Error) => void
  private config: typeof DEFAULT_CONFIG

  private faceLandmarker: any = null
  private stream: MediaStream | null = null
  private running = false
  private lastVideoTime = -1

  private pitchHistory: number[] = []
  private yawHistory: number[] = []

  constructor({ videoElement, onGesture, onNoFace = () => {}, onError = () => {}, config = {} }: LivenessCheckerOptions) {
    this.video = videoElement
    this.onGesture = onGesture
    this.onNoFace = onNoFace
    this.onError = onError
    this.config = { ...DEFAULT_CONFIG, ...config }

    this._loop = this._loop.bind(this)
  }

  /** Loads the model (if not already loaded) and starts the camera + detection loop. */
  async start() {
    try {
      if (!this.faceLandmarker) {
        await this._loadModel()
      }

      this.stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'user' },
        audio: false
      })
      this.video.srcObject = this.stream
      await this.video.play()

      this.running = true
      this.pitchHistory = []
      this.yawHistory = []
      requestAnimationFrame(this._loop)
    } catch (err) {
      this.onError(err as Error)
      throw err
    }
  }

  /** Stops the camera stream and detection loop. Safe to call multiple times. */
  stop() {
    this.running = false
    if (this.stream) {
      this.stream.getTracks().forEach(track => track.stop())
      this.stream = null
    }
    if (this.video) {
      this.video.srcObject = null
    }
  }

  /** Resets gesture history without stopping the camera — call between challenge attempts. */
  reset() {
    this.pitchHistory = []
    this.yawHistory = []
  }

  private async _loadModel() {
    // Dynamic import from CDN — cached by the browser after first fetch
    const vision = await import(
      /* @vite-ignore */
      'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14'
    )
    const { FaceLandmarker, FilesetResolver } = vision

    const filesetResolver = await FilesetResolver.forVisionTasks(
      'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/wasm'
    )

    this.faceLandmarker = await FaceLandmarker.createFromOptions(filesetResolver, {
      baseOptions: {
        modelAssetPath: 'https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task',
        delegate: 'GPU'
      },
      outputFacialTransformationMatrixes: true,
      runningMode: 'VIDEO',
      numFaces: 1
    })
  }

  private _loop() {
    if (!this.running) return

    if (this.video.currentTime !== this.lastVideoTime) {
      this.lastVideoTime = this.video.currentTime

      const results = this.faceLandmarker.detectForVideo(this.video, performance.now())

      if (results.faceLandmarks && results.faceLandmarks.length > 0) {
        let pitch = 0, yaw = 0
        if (results.facialTransformationMatrixes && results.facialTransformationMatrixes.length > 0) {
          const euler = this._matrixToEuler(results.facialTransformationMatrixes[0].data)
          pitch = euler.pitch
          yaw = euler.yaw
        }

        this._pushBounded(this.pitchHistory, pitch)
        this._pushBounded(this.yawHistory, yaw)

        const pitchRange = this._range(this.pitchHistory)
        const yawRange = this._range(this.yawHistory)

        let gesture: GestureType = 'none'
        if (this.pitchHistory.length >= 6 &&
            pitchRange > this.config.nodThresholdDeg &&
            this._hasReversal(this.pitchHistory)) {
          gesture = 'nod'
        } else if (this.yawHistory.length >= 6 && yawRange > this.config.turnThresholdDeg) {
          gesture = yaw > 0 ? 'turn_right' : 'turn_left'
        }

        this.onGesture({ gesture, pitch, yaw, pitchRange, yawRange })
      } else {
        this.onNoFace()
      }
    }

    requestAnimationFrame(this._loop)
  }

  private _pushBounded(arr: number[], value: number) {
    arr.push(value)
    if (arr.length > this.config.windowSize) arr.shift()
  }

  private _range(arr: number[]): number {
    if (arr.length === 0) return 0
    return Math.max(...arr) - Math.min(...arr)
  }

  private _hasReversal(values: number[]): boolean {
    if (values.length < 6) return false
    const mid = Math.floor(values.length / 2)
    const firstTrend = values[mid] - values[0]
    const secondTrend = values[values.length - 1] - values[mid]
    return firstTrend * secondTrend < 0 &&
      Math.abs(firstTrend) > this.config.minReversalDeg &&
      Math.abs(secondTrend) > this.config.minReversalDeg
  }

  private _matrixToEuler(m: number[]): { pitch: number; yaw: number } {
    const r00 = m[0], r10 = m[1], r20 = m[2]
    const r12 = m[9], r21 = m[6], r22 = m[10], r11 = m[5]

    const sy = Math.sqrt(r00 * r00 + r10 * r10)
    const singular = sy < 1e-6

    let x: number, y: number
    if (!singular) {
      x = Math.atan2(r21, r22)
      y = Math.atan2(-r20, sy)
    } else {
      x = Math.atan2(-r12, r11)
      y = Math.atan2(-r20, sy)
    }

    return {
      pitch: x * 180 / Math.PI,
      yaw: y * 180 / Math.PI
    }
  }
}
