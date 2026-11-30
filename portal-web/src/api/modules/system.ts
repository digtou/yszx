import { request } from '@/api/request'
import type { SiteSetting } from '@/stores/site'

/** 站点配置（04 §4.9 P-S01，公开） */
export const getSiteSetting = () => request.get<SiteSetting>('/settings')
