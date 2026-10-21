import { onBeforeUnmount, ref } from 'vue'

export function useCamera(videoRef: { value: HTMLVideoElement | null }) {
  const streaming = ref(false)
  const denied = ref(false)
  const unsupported = ref(false)
  let stream: MediaStream | null = null

  async function start() {
    if (!navigator.mediaDevices?.getUserMedia) {
      unsupported.value = true
      return
    }
    try {
      stream = await navigator.mediaDevices.getUserMedia({
        video: { width: 1280, height: 720, facingMode: 'user' },
      })
      if (videoRef.value) {
        videoRef.value.srcObject = stream
        await videoRef.value.play()
      }
      streaming.value = true
    } catch {
      denied.value = true
    }
  }

  function capture(): string | null {
    const el = videoRef.value
    if (!el || !streaming.value) return null
    const canvas = document.createElement('canvas')
    canvas.width = el.videoWidth || 1280
    canvas.height = el.videoHeight || 720
    canvas.getContext('2d')?.drawImage(el, 0, 0, canvas.width, canvas.height)
    return canvas.toDataURL('image/jpeg', 0.85)
  }

  function stop() {
    stream?.getTracks().forEach((t) => t.stop())
    stream = null
    streaming.value = false
  }

  onBeforeUnmount(stop)

  return { streaming, denied, unsupported, start, capture, stop }
}
