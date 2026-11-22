import { Link } from 'react-router-dom'
import {
  Baby,
  BookOpen,
  Brain,
  Briefcase,
  Compass,
  Gamepad2,
  GraduationCap,
  Landmark,
  Languages,
  Laptop,
  Palette,
  TrendingUp,
  type LucideIcon,
} from 'lucide-react'
import { cn } from '@/lib/utils.ts'
import type { CategoryResponse } from '@/types/catalog.ts'

interface CategoryVisual {
  icon: LucideIcon
  /** Màu icon dịu, không chói, hỗ trợ cả light và dark mode. */
  iconClass: string
}

const FALLBACK_VISUALS: CategoryVisual[] = [
  {
    icon: BookOpen,
    iconClass: 'text-rose-700 dark:text-rose-300',
  },
  {
    icon: TrendingUp,
    iconClass: 'text-emerald-700 dark:text-emerald-300',
  },
  {
    icon: Brain,
    iconClass: 'text-violet-700 dark:text-violet-300',
  },
  {
    icon: Laptop,
    iconClass: 'text-sky-700 dark:text-sky-300',
  },
  {
    icon: GraduationCap,
    iconClass: 'text-indigo-700 dark:text-indigo-300',
  },
  {
    icon: Languages,
    iconClass: 'text-teal-700 dark:text-teal-300',
  },
  {
    icon: Baby,
    iconClass: 'text-amber-700 dark:text-amber-300',
  },
  {
    icon: Palette,
    iconClass: 'text-pink-700 dark:text-pink-300',
  },
  {
    icon: Landmark,
    iconClass: 'text-stone-700 dark:text-stone-300',
  },
  {
    icon: Compass,
    iconClass: 'text-cyan-700 dark:text-cyan-300',
  },
]

const CATEGORY_RULES: Array<{ keywords: string[]; visual: CategoryVisual }> = [
  {
    keywords: ['van hoc', 'tieu thuyet', 'truyen ngan', 'tho', 'fiction', 'literature'],
    visual: FALLBACK_VISUALS[0],
  },
  {
    keywords: ['kinh te', 'kinh doanh', 'tai chinh', 'quan tri', 'marketing', 'business', 'finance'],
    visual: {
      icon: Briefcase,
      iconClass: 'text-emerald-700 dark:text-emerald-300',
    },
  },
  {
    keywords: ['tam ly', 'ky nang', 'self-help', 'tu duy', 'phat trien', 'psychology'],
    visual: FALLBACK_VISUALS[2],
  },
  {
    keywords: ['cong nghe', 'lap trinh', 'phan mem', 'khoa hoc', 'ky thuat', 'tech', 'science'],
    visual: FALLBACK_VISUALS[3],
  },
  {
    keywords: ['giao duc', 'giao trinh', 'hoc tap', 'tham khao', 'sgk', 'education'],
    visual: FALLBACK_VISUALS[4],
  },
  {
    keywords: ['ngoai ngu', 'tieng anh', 'tieng nhat', 'tieng han', 'ngon ngu', 'language'],
    visual: FALLBACK_VISUALS[5],
  },
  {
    keywords: ['thieu nhi', 'tre em', 'truyen tranh', 'manga', 'comic', 'kids'],
    visual: {
      icon: Baby,
      iconClass: 'text-orange-700 dark:text-orange-300',
    },
  },
  {
    keywords: ['nghe thuat', 'thiet ke', 'kien truc', 'nhiep anh', 'am nhac', 'art', 'design'],
    visual: FALLBACK_VISUALS[7],
  },
  {
    keywords: ['lich su', 'triet hoc', 'van hoa', 'xa hoi', 'chinh tri', 'history'],
    visual: FALLBACK_VISUALS[8],
  },
  {
    keywords: ['doi song', 'du lich', 'am thuc', 'giai tri', 'suc khoe', 'lifestyle'],
    visual: {
      icon: Gamepad2,
      iconClass: 'text-cyan-700 dark:text-cyan-300',
    },
  },
]

function normalizeText(value: string): string {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'd')
    .replace(/[-_]+/g, ' ')
    .toLowerCase()
}

function getCategoryVisual(category: CategoryResponse, index: number): CategoryVisual {
  const haystack = `${normalizeText(category.name)} ${normalizeText(category.slug)}`
  const matched = CATEGORY_RULES.find((rule) =>
    rule.keywords.some((keyword) => haystack.includes(keyword)),
  )
  return matched ? matched.visual : FALLBACK_VISUALS[index % FALLBACK_VISUALS.length]
}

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
          const { icon: Icon, iconClass } = getCategoryVisual(category, i)
          return (
            <Link
              key={category.id}
              to={`/books?categoryId=${category.id}`}
              className="group flex flex-col items-center gap-1.5 rounded-lg px-1 py-2.5 transition-colors hover:bg-muted/60 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring sm:gap-2"
            >
              <Icon
                className={cn(
                  'h-6 w-6 transition-transform duration-200 group-hover:scale-110 sm:h-7 sm:w-7',
                  iconClass,
                )}
                strokeWidth={1.75}
                aria-hidden="true"
              />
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
