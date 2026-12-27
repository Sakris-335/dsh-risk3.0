import http from './http'

import type {
  AdminUser,
  ApiResponse,
  DshVersion
} from '../types/api'

export interface DshVersionCreateRequest {
  version: string
  channel: 'STABLE' | 'PRERELEASE'
  releaseDate?: string | null
  sourceUrl?: string | null
}

export interface DshVersionUpdateRequest {
  channel: 'STABLE' | 'PRERELEASE'
  releaseDate?: string | null
  sourceUrl?: string | null
}

export interface AdminUserCreateRequest {
  username: string
  password: string
  displayName?: string | null
  role: 'ADMIN' | 'PUBLISHER'
}

export interface AdminUserResetPasswordRequest {
  newPassword: string
}

export interface AdminUserStatusRequest {
  status: 'ACTIVE' | 'DISABLED'
}

// 查询全部宿主版本，包括 ACTIVE 和 ARCHIVED。
export async function getAdminDshVersions(): Promise<DshVersion[]> {
  const response = await http.get<ApiResponse<DshVersion[]>>(
    '/admin/dsh-versions'
  )

  return response.data.data
}

// 创建宿主版本。
// 后端会在创建事务中生成对应的发布者重新确认请求。
export async function createAdminDshVersion(
  request: DshVersionCreateRequest
): Promise<DshVersion> {
  const response = await http.post<ApiResponse<DshVersion>>(
    '/admin/dsh-versions',
    request
  )

  return response.data.data
}

// 编辑宿主版本元数据，不修改版本号。
export async function updateAdminDshVersion(
  id: number,
  request: DshVersionUpdateRequest
): Promise<DshVersion> {
  const response = await http.put<ApiResponse<DshVersion>>(
    `/admin/dsh-versions/${id}`,
    request
  )

  return response.data.data
}

// 归档或恢复宿主版本。
export async function updateAdminDshVersionStatus(
  id: number,
  status: 'ACTIVE' | 'ARCHIVED'
): Promise<DshVersion> {
  const response = await http.patch<ApiResponse<DshVersion>>(
    `/admin/dsh-versions/${id}/status`,
    { status }
  )

  return response.data.data
}

// 查询全部账号。
export async function getAdminUsers(): Promise<AdminUser[]> {
  const response = await http.get<ApiResponse<AdminUser[]>>(
    '/admin/users'
  )

  return response.data.data
}

// 创建账号。
export async function createAdminUser(
  request: AdminUserCreateRequest
): Promise<AdminUser> {
  const response = await http.post<ApiResponse<AdminUser>>(
    '/admin/users',
    request
  )

  return response.data.data
}

// 重置账号密码。
export async function resetAdminUserPassword(
  userId: number,
  request: AdminUserResetPasswordRequest
): Promise<AdminUser> {
  const response = await http.post<ApiResponse<AdminUser>>(
    `/admin/users/${userId}/reset-password`,
    request
  )

  return response.data.data
}

// 启用或禁用账号。
export async function updateAdminUserStatus(
  userId: number,
  status: 'ACTIVE' | 'DISABLED'
): Promise<AdminUser> {
  const response = await http.patch<ApiResponse<AdminUser>>(
    `/admin/users/${userId}/status`,
    { status }
  )

  return response.data.data
}
