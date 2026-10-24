import { useNavigate } from 'react-router-dom'
import { ShieldAlert } from 'lucide-react'
import { Button } from '@/features/shared/ui/Button.tsx'

/** 403 — truy cập khu vực admin khi không có quyền. */
export function ForbiddenPage() {
  const navigate = useNavigate()
  return (
    <div className="flex flex-col items-center justify-center gap-4 py-24 text-center">
      <ShieldAlert className="h-10 w-10 text-destructive" aria-hidden="true" />
      <h1 className="text-xl font-semibold">Không có quyền truy cập</h1>
      <p className="max-w-md text-sm text-muted-foreground">
        Tài khoản của bạn không có quyền quản trị. Vui lòng liên hệ quản trị viên nếu cần.
      </p>
      <Button variant="outline" onClick={() => navigate('/')}>
        Về trang chủ
      </Button>
    </div>
  )
}
