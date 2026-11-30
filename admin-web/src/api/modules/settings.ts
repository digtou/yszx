import { request } from '@/api/request'

/**
 * 系统设置接口（04 §5.12 A-T01~A-T03）与文件上传（04 §5.13 A-F01）。
 */

export interface SettingResponse {
  siteName: string
  siteDescription: string | null
  logoUrl: string | null
  defaultAvatar: string | null
}

export interface SettingSaveRequest {
  siteName: string
  siteDescription?: string | null
  logoUrl?: string | null
  defaultAvatar?: string | null
}

export interface FileUploadResponse {
  url: string
}

/** A-T01 读取设置 */
export const getSettings = () => request.get<SettingResponse>('/settings')

/** A-T02 保存设置（返回保存后最新配置） */
export const saveSettings = (data: SettingSaveRequest) =>
  request.put<SettingResponse>('/settings', data)

/** A-T03 恢复默认设置 */
export const resetSettings = () => request.post<SettingResponse>('/settings/reset')

/** A-F01 上传图片（JPG/PNG、≤5MB、宽高 ≤1024×1024） */
export const uploadImage = (file: File) => {
  const form = new FormData()
  form.append('file', file)
  return request.post<FileUploadResponse>('/files/image', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
}
