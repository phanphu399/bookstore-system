import { useCallback, useEffect, useState } from 'react'

interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>
}

/**
 * Quản lý luồng cài đặt PWA (docs UC #12):
 * - Bắt beforeinstallprompt khi trình duyệt đủ điều kiện cài app.
 * - canInstall = có nút "Cài đặt app" hiển thị; install() gọi prompt.
 */
export function usePwaInstall() {
  const [deferred, setDeferred] = useState<BeforeInstallPromptEvent | null>(null)
  const [installed, setInstalled] = useState(false)

  useEffect(() => {
    const onPrompt = (event: Event) => {
      event.preventDefault()
      setDeferred(event as BeforeInstallPromptEvent)
    }
    const onInstalled = () => {
      setInstalled(true)
      setDeferred(null)
    }
    window.addEventListener('beforeinstallprompt', onPrompt)
    window.addEventListener('appinstalled', onInstalled)
    return () => {
      window.removeEventListener('beforeinstallprompt', onPrompt)
      window.removeEventListener('appinstalled', onInstalled)
    }
  }, [])

  const install = useCallback(async () => {
    if (!deferred) return false
    await deferred.prompt()
    const { outcome } = await deferred.userChoice
    if (outcome === 'accepted') setInstalled(true)
    setDeferred(null)
    return outcome === 'accepted'
  }, [deferred])

  return { canInstall: !!deferred && !installed, installed, install }
}

/** Ngăn chặn lỗi TypeScript khi dùng API PWA chưa nằm trong lib chuẩn. */
export type PwaInstall = ReturnType<typeof usePwaInstall>