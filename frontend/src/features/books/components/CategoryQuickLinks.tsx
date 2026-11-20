import { Link } from 'react-router-dom'
import {
  Baby,
  BookOpen,
  Brain,
  Briefcase,
  Gamepad2,
  GraduationCap,
  Languages,
  Laptop,
  Palette,
  TrendingUp,
} from 'lucide-react'
import type { CategoryResponse } from '@/types/catalog.ts'

/** Icon dùng luân phiên cho các danh mục cha — không có ảnh danh mục nên dùng icon. */
const ICONS = [
  BookOpen,
  TrendingUp,
  Brain,
  Briefcase,
  GraduationCap,
  Languages,
  Baby,
  Palette,
  Gamepad2,
  Laptop,
]

interface CategoryQuickLinksProps {
  categories: CategoryResponse[]
}

/**
 * Hàng danh mục nhanh (kiểu hàng icon trang chủ novera): chỉ hiện danh mục cha,
 * bấm vào sang trang kho sách đã lọc sẵn theo danh mục.
 */
export function CategoryQuickLinks({ categories }: CategoryQuickLinksProps) {
  const parents = categories.filter((c) => c.parentId == null).slice(0, 10)
  if (parents.length === 0) return null

  return (
    <section>
      <div className="grid grid-cols-5 gap-1 sm:grid-cols-6 sm:gap-2 md:grid-cols-8 lg:grid-cols-10">
        {parents.map((category, i) => {
          const Icon = ICONS[i % ICONS.length]
          return (
            <Link
              key={category.id}
              to={`/books?categoryId=${category.id}`}
              className="group flex flex-col items-center gap-1.5 rounded-lg px-1 py-2 transition-colors hover:bg-muted/70 sm:gap-2"
            >
              <span className="flex h-11 w-11 items-center justify-center rounded-full bg-primary/10 text-primary transition-colors group-hover:bg-primary group-hover:text-primary-foreground sm:h-12 sm:w-12">
                <Icon className="h-5 w-5" />
              </span>
              <span className="line-clamp-2 text-center text-[10.5px] font-medium leading-tight text-foreground sm:text-xs">
                {category.name}
              </span>
            </Link>
          )
        })}
      </div>
    </section>
  )
}
