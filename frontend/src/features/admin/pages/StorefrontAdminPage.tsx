import { PageHeader } from '@/features/shared/ui/PageHeader.tsx'
import { BannersTab } from '@/features/admin/pages/BannersTab.tsx'

/** Quản trị banner trang chủ (V61). */
export function StorefrontAdminPage() {
  return (
    <div className="space-y-6">
      <PageHeader
        title="Banner trang chủ"
        description="Quản lý banner HERO / SIDE / WIDE hiển thị ở trang chủ: chữ, màu, link và ảnh URL."
      />
      <BannersTab />
    </div>
  )
}