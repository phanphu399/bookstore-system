import { http } from '@/api/client.ts'
import type { HomepageConfig, SiteSettings } from '@/types/cms.ts'

export const cmsApi = {
  async getSiteSettings(): Promise<SiteSettings> {
    const { data } = await http.get<SiteSettings>('/public/site-settings')
    return data
  },

  async getHomepageConfig(): Promise<HomepageConfig> {
    const { data } = await http.get<HomepageConfig>('/public/homepage-config')
    return data
  },
}