import { useNavigate } from 'react-router-dom'
import { Button } from '@/features/shared/ui/Button.tsx'

/**
 * Trang 404 — dùng chung (docs 05 §5: error boundary + toast ở phase sau).
 */
export function NotFoundPage() {
  const navigate = useNavigate()
  return (
    <div className="flex flex-col items-center justify-center gap-4 py-24 text-center">
      <p className="text-6xl font-bold text-muted-foreground">404</p>
      <h1 className="text-xl font-semibold">Không tìm thấy trang</h1>
      <Button variant="outline" onClick={() => navigate('/')}>
        Về trang chủ
      </Button>
    </div>
  )
}