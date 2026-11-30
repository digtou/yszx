import { request } from '@/api/request'
import type { PageResult } from '@/types/api'

/**
 * 后台用户管理接口（04 §5.9 A-M01~A-M09）。
 * 时间字段为 Asia/Shanghai 展示值（后端 TimeUtil 转换后返回）。
 */

export interface UserRow {
  id: number
  username: string
  mobile: string | null
  email: string | null
  roleId: number
  roleName: string
  roleCode: string
  status: number
  isBuiltin: number
  lastLoginAt: string | null
  createdAt: string
}

export interface UserListParams {
  keyword?: string
  roleId?: number
  status?: number
  page?: number
  pageSize?: number
}

export interface UserCreateRequest {
  username: string
  mobile: string
  email?: string | null
  roleId: number
  password: string
  status: number
}

export interface UserUpdateRequest {
  username: string
  mobile: string
  email?: string | null
  roleId: number
  newPassword?: string | null
  status: number
}

export interface UserDetailResponse {
  id: number
  username: string
  mobile: string | null
  email: string | null
  roleId: number
  roleName: string
  roleCode: string
  status: number
  isBuiltin: number
  lastLoginAt: string | null
  createdAt: string
  avatarUrl: string | null
  recentLogs: RecentLog[]
}

export interface RecentLog {
  id: number
  action: string
  targetType: string
  targetName: string
  createdAt: string
}

export interface RoleOption {
  id: number
  name: string
  code: string
}

export interface ResetPasswordResponse {
  defaultPassword: string
}

/** A-M01 用户列表 */
export const getUserList = (params: UserListParams) =>
  request.get<PageResult<UserRow>>('/users', { params })

/** A-M02 新增用户 */
export const createUser = (data: UserCreateRequest) => request.post<void>('/users', data)

/** A-M03 编辑用户 */
export const updateUser = (id: number, data: UserUpdateRequest) =>
  request.put<void>(`/users/${id}`, data)

/** A-M04 批量启用/禁用 */
export const batchUserStatus = (ids: number[], status: number) =>
  request.put<void>('/users/batch-status', { ids, status })

/** A-M05 删除用户 */
export const deleteUser = (id: number) => request.delete<void>(`/users/${id}`)

/** A-M06 批量删除 */
export const batchDeleteUsers = (ids: number[]) => request.delete<void>('/users/batch', { data: ids })

/** A-M07 重置密码（返回默认密码明文一次） */
export const resetUserPassword = (id: number) =>
  request.post<ResetPasswordResponse>(`/users/${id}/reset-password`)

/** A-M08 用户详情 + 最近操作 */
export const getUserDetail = (id: number) => request.get<UserDetailResponse>(`/users/${id}/detail`)

/** A-M09 角色下拉（排除超管） */
export const getRoleOptions = () => request.get<RoleOption[]>('/users/role-options')
