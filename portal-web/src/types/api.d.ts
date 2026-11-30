/**
 * 后端统一响应结构（04 §2.3）。
 *
 * 正式类型由后端 openapi.json 经 openapi-typescript 生成到
 * src/types/generated/（D21，不手工维护），业务模块先在此声明公共部分。
 */
export interface ApiResponse<T> {
  code: number
  message: string
  data: T | null
  fieldErrors?: { field: string; reason: string }[] | null
  fileErrors?: { row: number; field: string; reason: string }[] | null
}

/** 统一分页结构（04 §2.4，page 从 1 起） */
export interface PageResult<T> {
  list: T[]
  total: number
  page: number
  pageSize: number
}
