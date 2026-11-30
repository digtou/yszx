import axios from 'axios'
import { request } from '@/api/request'
import { getAccessToken } from '@/utils/token'
import type { PageResult } from '@/types/api'

/**
 * 操作日志接口（04 §5.11 A-G01~A-G04）。
 * operationType 为需求 4.5.3 的筛选标签（附录 C），后端映射为 action 集合。
 */

/** 筛选标签（与需求 4.5.3 / 04 附录 C 一致），"全部" = 不过滤 */
export const OPERATION_TYPE_OPTIONS = [
  '全部',
  '登录',
  '新增|创建|上传',
  '修改|更新|编辑',
  '删除',
  '禁用|启用',
  '其他',
] as const

export interface LogRow {
  id: number
  username: string
  action: string
  targetType: string
  targetName: string
  ip: string
  createdAt: string
}

export interface LogListParams {
  keyword?: string
  operationType?: string
  startDate?: string
  endDate?: string
  page?: number
  pageSize?: number
}

/** A-G01 日志列表 */
export const getLogList = (params: LogListParams) =>
  request.get<PageResult<LogRow>>('/logs', { params })

/** A-G02 日志详情 */
export const getLogDetail = (id: number) => request.get<LogRow>(`/logs/${id}`)

/**
 * A-G03 导出 CSV：走 blob 下载（需携带 Authorization 头，不能用 <a> 直链）。
 * 文件名优先取 RFC 5987 filename*（04 §2.10），失败则回退固定名。
 */
export async function exportLogs(params: Omit<LogListParams, 'page' | 'pageSize'>): Promise<void> {
  const response = await axios.get('/api/admin/v1/logs/export', {
    params,
    responseType: 'blob',
    headers: { Authorization: `Bearer ${getAccessToken()}` },
  })
  const disposition = response.headers['content-disposition'] as string | undefined
  const blob = new Blob([response.data], { type: 'text/csv;charset=utf-8' })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = parseFilenameStar(disposition) || `操作日志_${formatTimestamp(new Date())}.csv`
  link.click()
  URL.revokeObjectURL(link.href)
}

/** A-G04 清空日志（物理删除，清空动作自身留痕） */
export const clearLogs = () => request.delete<void>('/logs')

/** 解析 RFC 5987 filename*（优先）与 RFC 2047/普通 filename 兜底 */
function parseFilenameStar(disposition: string | undefined): string | null {
  if (!disposition) return null
  const star = /filename\*=UTF-8''([^;]+)/i.exec(disposition)
  if (star) {
    try {
      return decodeURIComponent(star[1])
    } catch {
      /* 落到普通 filename */
    }
  }
  const plain = /filename="?([^";]+)"?/i.exec(disposition)
  return plain ? plain[1] : null
}

function formatTimestamp(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return (
    `${date.getFullYear()}${pad(date.getMonth() + 1)}${pad(date.getDate())}` +
    `${pad(date.getHours())}${pad(date.getMinutes())}${pad(date.getSeconds())}`
  )
}
