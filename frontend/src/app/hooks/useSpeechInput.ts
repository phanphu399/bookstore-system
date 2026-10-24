import { useCallback, useEffect, useRef, useState } from 'react'

export interface SpeechInputResult {
  listening: boolean
  supported: boolean
  error: string | null
  toggle: () => void
  stop: () => void
}

interface SpeechRecognitionLike extends EventTarget {
  continuous: boolean
  interimResults: boolean
  lang: string
  start: () => void
  stop: () => void
  abort?: () => void
  onend: (() => void) | null
  onerror: ((event: SpeechRecognitionErrorEventLike) => void) | null
  onresult: ((event: SpeechRecognitionResultEventLike) => void) | null
}

interface SpeechRecognitionErrorEventLike {
  error: string
  message?: string
}

interface SpeechRecognitionResultEventLike {
  readonly resultIndex: number
  readonly results: ArrayLike<{
    readonly isFinal: boolean
    readonly length: number
    item(index: number): unknown
    [index: number]: TranscribedAlternative | undefined
  }>
}

interface TranscribedAlternative {
  readonly transcript: string
}

type SpeechRecognitionConstructor = new () => SpeechRecognitionLike

function getSpeechRecognition(): SpeechRecognitionConstructor | null {
  const w = window as unknown as Record<string, unknown>
  const Ctor =
    (w.SpeechRecognition as SpeechRecognitionConstructor | undefined) ??
    (w.webkitSpeechRecognition as SpeechRecognitionConstructor | undefined)
  return Ctor ?? null
}

/**
 * Nhập liệu bằng giọng nói (docs UC #13 — Web Speech API).
 * - Hỗ trợ Chrome/Edge (webkitSpeechRecognition); trả supported=false nơi khác.
 * - Nhận diện tiếng Việt (vi-VN), gom transcript tạm thời + cuối cùng.
 * - Trả về transcript qua callback để component gắn text vào ô input.
 */
export function useSpeechInput(onTranscript: (finalText: string) => void): SpeechInputResult {
  const [listening, setListening] = useState(false)
  const [unsupported] = useState(() => getSpeechRecognition() === null)
  const [error, setError] = useState<string | null>(null)
  const recognitionRef = useRef<SpeechRecognitionLike | null>(null)
  const onTranscriptRef = useRef(onTranscript)

  useEffect(() => {
    onTranscriptRef.current = onTranscript
  })

  const stop = useCallback(() => {
    recognitionRef.current?.stop()
    setListening(false)
  }, [])

  const start = useCallback(() => {
    const Ctor = getSpeechRecognition()
    if (!Ctor) {
      setError('Trình duyệt chưa hỗ trợ nhập liệu bằng giọng nói.')
      return
    }
    setError(null)
    const recognition = new Ctor()
    recognition.lang = 'vi-VN'
    recognition.interimResults = true
    recognition.continuous = false

    recognition.onresult = (event) => {
      let interim = ''
      let final = ''
      for (let i = event.resultIndex; i < event.results.length; i++) {
        const result = event.results[i]
        const transcript = result[0]?.transcript ?? ''
        if (result.isFinal) {
          final += transcript
        } else {
          interim += transcript
        }
      }
      const combined = `${final}${interim}`.trim()
      if (combined) onTranscriptRef.current(combined)
    }
    recognition.onerror = (event) => {
      if (event.error === 'not-allowed' || event.error === 'service-not-allowed') {
        setError('Bạn đã từ chối quyền dùng micro.')
      } else if (event.error === 'no-speech') {
        setError('Không nghe thấy giọng nói, thử lại nhé.')
      } else if (event.error !== 'aborted') {
        setError(`Lỗi nhận diện giọng nói (${event.error}).`)
      }
      setListening(false)
    }
    recognition.onend = () => setListening(false)

    recognitionRef.current = recognition
    try {
      recognition.start()
      setListening(true)
    } catch {
      setListening(false)
    }
  }, [])

  const toggle = useCallback(() => {
    if (listening) stop()
    else start()
  }, [listening, stop, start])

  useEffect(() => {
    return () => {
      recognitionRef.current?.abort?.()
    }
  }, [])

  return { listening, supported: !unsupported, error, toggle, stop }
}

export type SpeechInput = ReturnType<typeof useSpeechInput>