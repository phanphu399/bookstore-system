export interface RecentlyViewedItem {
  id: string
  slug: string
  title: string
  imageUrl: string | null
  price: number
}

const STORAGE_KEY = 'Novera_recently_viewed_v1'
const MAX_ITEMS = 12

export function getRecentlyViewed(): RecentlyViewedItem[] {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY)
    if (!raw) {
      return []
    }
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) {
      return []
    }
    return parsed.filter(
      (item): item is RecentlyViewedItem =>
        !!item &&
        typeof item === 'object' &&
        typeof (item as RecentlyViewedItem).id === 'string' &&
        typeof (item as RecentlyViewedItem).title === 'string',
    )
  } catch {
    return []
  }
}

export function saveRecentlyViewed(item: RecentlyViewedItem): void {
  try {
    const items = getRecentlyViewed().filter((existing) => existing.id !== item.id)
    items.unshift(item)
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(items.slice(0, MAX_ITEMS)))
  } catch {
    return
  }
}
