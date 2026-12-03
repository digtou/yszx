import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import type { ApiResponse } from '@/types/api'
import { clearTokens, getAccessToken, getRefreshToken, isRemembered, saveTokens } from '@/utils/token'

/**
 * 学员端统一请求封装（CLAUDE.md §6.7：接口调用统一封装，不在页面散写）。
 *
 * - 自动携带 Authorization 头（02 D7）
 * - 统一解包 {code,message,data}；业务失败按 04 附录 B 提示
 * - 401（10001）时先静默刷新令牌（P-A07 单飞，仅重试一次）再重放原请求；
 *   刷新失败清空令牌并跳登录页
 */
const instance: AxiosInstance = axios.create({
  baseURL: '/api/portal/v1',
  timeout: 30_000,
})

instance.interceptors.request.use((config) => {
  const token = getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/** 单飞刷新：并发 401 只触发一次刷新，其余请求等待同一结果 */
let refreshing: Promise<boolean> | null = null

function refreshSession(): Promise<boolean> {
  if (!refreshing) {
    refreshing = (async () => {
      try {
        const rt = getRefreshToken()
        if (!rt) return false
        // 原生 axios：绕过本拦截器，避免刷新请求自身 401 递归
        const res = await axios.post('/api/portal/v1/auth/refresh', undefined, {
          headers: { 'X-Refresh-Token': rt },
        })
        const body = res.data as ApiResponse<{ accessToken: string; refreshToken: string }>
        if (body.code !== 0 || !body.data) return false
        saveTokens(body.data.accessToken, body.data.refreshToken, isRemembered())
        return true
      } catch {
        return false
      } finally {
        refreshing = null
      }
    })()
  }
  return refreshing
}

instance.interceptors.response.use(
  (response) => {
    const body = response.data as ApiResponse<unknown>
    if (body.code !== 0) {
      ElMessage.error(body.message || '请求失败')
      const err = new Error(body.message) as Error & { code?: number }
      err.code = body.code
      return Promise.reject(err)
    }
    // 直接返回 data 层
    return body.data as never
  },
  async (error) => {
    const status = error.response?.status
    const body = error.response?.data as ApiResponse<unknown> | undefined
    // error.config 为 axios 内部请求配置（请求拦截器已确保 headers 存在）
    const config = error.config as
      | { url?: string; headers: Record<string, unknown>; _retried?: boolean }
      | undefined

    if (status === 401 && body?.code === 10001) {
      const url = String(config?.url ?? '')
      // 公开端点（/auth/**）与已重试请求不再刷新；其余先静默续期再重放一次
      if (config && !config._retried && !url.startsWith('/auth/')) {
        config._retried = true
        if (await refreshSession()) {
          config.headers.Authorization = `Bearer ${getAccessToken()}`
          return instance(config as AxiosRequestConfig)
        }
      }
      clearTokens()
      const current = window.location.pathname + window.location.search
      if (!current.startsWith('/login')) {
        window.location.href = `/login?redirect=${encodeURIComponent(current)}`
      }
      return Promise.reject(error)
    }
    ElMessage.error(body?.message || '网络异常，请稍后重试')
    // 携带业务码（如 20008 会话过期 / 20010 AI 不可用），供调用方分支处理
    if (body?.code) {
      ;(error as { code?: number }).code = body.code
    }
    return Promise.reject(error)
  },
)

/** 供非 axios 场景（如 SSE fetch）静默续期，返回是否刷新成功 */
export function refreshAccessToken(): Promise<boolean> {
  return refreshSession()
}

/** 统一请求方法：泛型 T 为 data 层类型 */
export const request = {
  get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return instance.get(url, config) as Promise<T>
  },
  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return instance.post(url, data, config) as Promise<T>
  },
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return instance.put(url, data, config) as Promise<T>
  },
  delete<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return instance.delete(url, config) as Promise<T>
  },
}
