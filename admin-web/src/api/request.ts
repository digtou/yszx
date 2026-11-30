import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import type { ApiResponse } from '@/types/api'
import { getAccessToken, clearTokens } from '@/utils/token'

/**
 * 管理端统一请求封装（CLAUDE.md §6.7）。
 *
 * - 自动携带 Authorization 头
 * - 统一解包 {code,message,data}
 * - 401（10001）时清空令牌并跳登录页
 */
const instance: AxiosInstance = axios.create({
  baseURL: '/api/admin/v1',
  timeout: 30_000,
})

instance.interceptors.request.use((config) => {
  const token = getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

instance.interceptors.response.use(
  (response) => {
    const body = response.data as ApiResponse<unknown>
    if (body.code !== 0) {
      ElMessage.error(body.message || '请求失败')
      return Promise.reject(new Error(body.message))
    }
    return body.data as never
  },
  (error) => {
    const status = error.response?.status
    const body = error.response?.data as ApiResponse<unknown> | undefined
    if (status === 401 && body?.code === 10001) {
      clearTokens()
      window.location.href = '/admin/login'
    } else {
      ElMessage.error(body?.message || '网络异常，请稍后重试')
    }
    return Promise.reject(error)
  },
)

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
