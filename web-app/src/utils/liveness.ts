export function isNativeBridgeAvailable(): boolean {
  return typeof window !== 'undefined' && typeof (window as any).nativeBridge?.analyzeFrame !== 'undefined'
}

export function startNativeLivenessCheck() {
  if (typeof window !== 'undefined' && (window as any).nativeBridge?.startLivenessCheck) {
    ;(window as any).nativeBridge.startLivenessCheck()
  }
}

export interface NativeAnalysisResult {
  success: boolean
  gesture: 'NONE' | 'NOD' | 'TURN_LEFT' | 'TURN_RIGHT'
  pitch: number
  yaw: number
  pitchRange: number
  yawRange: number
  error: string
}

export async function sendFrameToNative(base64Frame: string): Promise<NativeAnalysisResult> {
  if (isNativeBridgeAvailable()) {
    return new Promise((resolve) => {
      const handler = (e: Event) => {
        const detail = (e as CustomEvent).detail
        if (detail.type === 'FRAME_ANALYSIS_RESULT') {
          window.removeEventListener('nativeBridgeMessage', handler)
          resolve({
            success: detail.success,
            gesture: detail.gesture,
            pitch: detail.pitch,
            yaw: detail.yaw,
            pitchRange: detail.pitchRange,
            yawRange: detail.yawRange,
            error: detail.error
          })
        }
      }
      window.addEventListener('nativeBridgeMessage', handler)
      ;(window as any).nativeBridge.analyzeFrame(base64Frame)
    })
  }
  return {
    success: false,
    gesture: 'NONE',
    pitch: 0,
    yaw: 0,
    pitchRange: 0,
    yawRange: 0,
    error: 'Native bridge unavailable'
  }
}
