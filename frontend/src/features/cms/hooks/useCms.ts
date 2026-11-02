import { useQuery } from '@tanstack/react-query'
import { cmsApi } from '@/api/cms.ts'
import { queryKeys } from '@/lib/query-keys.ts'
import type { HomepageConfig, HomepageSection, SiteSettings } from '@/types/cms.ts'

/** Cấu hình website (logo/tên/hotline/footer...) do admin quản lý. */
export function useSiteSettings() {
  const query = useQuery({
    queryKey: queryKeys.siteSettings,
    queryFn: cmsApi.getSiteSettings,
    staleTime: 10 * 60_000,
    retry: false,
  })
  const settings: SiteSettings | undefined = query.data
  return { settings, isLoading: query.isLoading, refetch: query.refetch }
}

/** Cấu hình trang chủ (các khối + flash sale + thẻ trình độ) do admin quản lý. */
export function useHomepageConfig() {
  const query = useQuery({
    queryKey: queryKeys.homepageConfig,
    queryFn: cmsApi.getHomepageConfig,
    staleTime: 5 * 60_000,
    retry: false,
  })
  const config: HomepageConfig | undefined = query.data
  return { config, isLoading: query.isLoading, refetch: query.refetch }
}

/** Tra cứu nhanh 1 khối trang chủ theo sectionKey. */
export function findSection(
  config: HomepageConfig | undefined,
  key: string,
): HomepageSection | undefined {
  return config?.sections.find((section) => section.sectionKey === key)
}