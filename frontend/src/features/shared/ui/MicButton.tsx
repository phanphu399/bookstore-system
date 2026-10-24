import { useEffect } from 'react'
import { Mic } from 'lucide-react'
import { useSpeechInput } from '@/app/hooks/useSpeechInput.ts'
import { cn } from '@/lib/utils.ts'

export interface MicButtonProps {
  onTranscript: (text: string) => void
  className?: string
  title?: string
}

/**
 * Nút thu giọng nói (docs UC #13): bấm để nói, transcript liên tục đổ vào
 * ô input qua callback. Không hiện (null) nếu trình duyệt không hỗ trợ.
 */
export function MicButton({ onTranscript, className, title }: MicButtonProps) {
  const { supported, listening, toggle, stop } = useSpeechInput(onTranscript)

  useEffect(() => {
    if (!supported) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && listening) stop()
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [supported, listening, stop])

  if (!supported) return null

  return (
    <button
      type="button"
      onClick={toggle}
      aria-label={listening ? 'Dừng nhập giọng nói' : 'Nhập bằng giọng nói'}
      title={title ?? (listening ? 'Dừng (Esc)' : 'Nhập bằng giọng nói')}
      className={cn(
        'inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-xl transition-colors',
        listening
          ? 'bg-destructive/10 text-destructive'
          : 'text-muted-foreground hover:text-[#3155E8] hover:bg-[#3155E8]/10',
        className,
      )}
    >
      <Mic className={cn('h-4.5 w-4.5', listening && 'animate-pulse')} />
    </button>
  )
}