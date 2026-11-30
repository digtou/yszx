/**
 * 后端统一响应结构（04 §2.3）。正式类型由 openapi.json 生成（D21）。
 */
export interface ApiResponse<T> {
  code: number
  message: string
  data: T | null
  fieldErrors?: { field: string; reason: string }[] | null
  fileErrors?: { row: number; field: string; reason: string }[] | null
}

export interface PageResult<T> {
  list: T[]
  total: number
  page: number
  pageSize: number
}
