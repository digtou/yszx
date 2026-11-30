import { request } from '@/api/request'

/**
 * 角色权限接口（04 §5.10 A-L01~A-L05）：仅超管可访问（后端校验）。
 */

export interface RoleCard {
  id: number
  name: string
  code: string
  description: string | null
  userCount: number
  isSuperAdmin: boolean
  /** 已授权叶子权限码 */
  permissions: string[]
}

export interface RoleCreateRequest {
  name: string
  code: string
  description?: string | null
}

export interface PermissionLeaf {
  id: number
  name: string
  code: string
  checked: boolean
}

export interface PermissionGroup {
  id: number
  name: string
  code: string
  permissions: PermissionLeaf[]
}

export interface PermissionTree {
  groups: PermissionGroup[]
}

/** A-L01 角色卡片列表（全量） */
export const getRoles = () => request.get<RoleCard[]>('/roles')

/** A-L02 新增角色 */
export const createRole = (data: RoleCreateRequest) => request.post<void>('/roles', data)

/** A-L03 删除角色 */
export const deleteRole = (id: number) => request.delete<void>(`/roles/${id}`)

/** A-L04 权限树（含勾选状态；roleId 缺省 = 全部未勾选，可作权限码→中文名映射表） */
export const getPermissionTree = (roleId?: number) =>
  request.get<PermissionTree>('/permissions/tree', { params: { roleId } })

/** A-L05 保存角色权限（全量覆盖） */
export const saveRolePermissions = (id: number, permissionIds: number[]) =>
  request.put<void>(`/roles/${id}/permissions`, { permissionIds })
