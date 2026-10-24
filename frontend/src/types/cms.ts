export interface SiteSettings {
  siteName: string
  siteLogoUrl?: string | null
  siteFaviconUrl?: string | null
  hotline?: string | null
  email?: string | null
  address?: string | null
  footerText?: string | null
  footerHtml?: string | null
  facebookUrl?: string | null
  instagramUrl?: string | null
  tiktokUrl?: string | null
  youtubeUrl?: string | null
  zaloUrl?: string | null
  mapEmbedUrl?: string | null
  copyrightText?: string | null
  metaTitle?: string | null
  metaDescription?: string | null
  themePrimary?: string | null
}

export interface HomepageSection {
  id: number
  sectionKey: string
  sectionType: string
  title?: string | null
  subtitle?: string | null
  description?: string | null
  isEnabled: boolean
  sortOrder: number
  showTitle: boolean
  href?: string | null
  iconKey?: string | null
  accentClass?: string | null
  queryConfig?: unknown
  uiConfig?: unknown
}

export interface FlashSaleCampaign {
  id: number
  name: string
  isActive: boolean
  startAt?: string | null
  endAt?: string | null
  description?: string | null
  bannerImageUrl?: string | null
  bannerLink?: string | null
  priority?: number
}

export interface HomepageLevelCard {
  id: number
  title: string
  subtitle?: string | null
  description?: string | null
  iconKey?: string | null
  colorClass?: string | null
  imageUrl?: string | null
  link?: string | null
  orderIndex: number
  isActive?: boolean
}

export interface HomepageConfig {
  sections: HomepageSection[]
  flashSale: FlashSaleCampaign | null
  levelCards: HomepageLevelCard[]
}