import { useEffect, useRef } from 'react'

interface TurnstileApi {
  render: (
    container: HTMLElement,
    options: {
      sitekey: string
      callback: (token: string) => void
      'expired-callback'?: () => void
      'error-callback'?: () => void
    },
  ) => string
  remove: (widgetId: string) => void
}

declare global {
  interface Window {
    turnstile?: TurnstileApi
  }
}

const SCRIPT_SRC = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit'
const SCRIPT_FLAG = 'data-turnstile-script'

interface TurnstileWidgetProps {
  /** Site key Cloudflare; rỗng → không render gì (tính năng tắt). */
  siteKey: string
  /** Nhận token khi xác minh xong, null khi hết hạn/lỗi. */
  onToken: (token: string | null) => void
}

/**
 * Widget Cloudflare Turnstile (chống bot). Chỉ tải script và render khi có site key;
 * nếu chưa cấu hình thì render rỗng để luồng đặt hàng vẫn hoạt động bình thường.
 */
export function TurnstileWidget({ siteKey, onToken }: TurnstileWidgetProps) {
  const containerRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!siteKey || !containerRef.current) return
    let widgetId: string | undefined
    let cancelled = false

    const render = () => {
      if (cancelled || !containerRef.current || !window.turnstile) return
      widgetId = window.turnstile.render(containerRef.current, {
        sitekey: siteKey,
        callback: (token) => onToken(token),
        'expired-callback': () => onToken(null),
        'error-callback': () => onToken(null),
      })
    }

    if (window.turnstile) {
      render()
    } else if (document.querySelector(`script[${SCRIPT_FLAG}]`)) {
      document.querySelector<HTMLScriptElement>(`script[${SCRIPT_FLAG}]`)?.addEventListener('load', render)
    } else {
      const script = document.createElement('script')
      script.src = SCRIPT_SRC
      script.async = true
      script.defer = true
      script.setAttribute(SCRIPT_FLAG, 'true')
      script.addEventListener('load', render)
      document.head.appendChild(script)
    }

    return () => {
      cancelled = true
      if (widgetId && window.turnstile) window.turnstile.remove(widgetId)
    }
  }, [siteKey, onToken])

  if (!siteKey) return null
  return <div ref={containerRef} className="flex justify-center" />
}
