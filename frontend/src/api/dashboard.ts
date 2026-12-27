import http from './http'

import type {
  ApiResponse,
  AdminStatistics,
  PublicStatistics,
  DshVersion
} from '../types/api'

// 公开宿主版本列表
export async function getPublicDshVersions(): Promise<DshVersion[]> {
  const response = await http.get<ApiResponse<DshVersion[]>>(
    '/dsh-versions'
  )

  return response.data.data
}

// 公开生态统计概览
export async function getPublicStatistics(): Promise<PublicStatistics> {
  const response = await http.get<ApiResponse<PublicStatistics>>(
    '/stats/overview'
  )

  return response.data.data
}

// 管理员统计概览
export async function getAdminStatistics(): Promise<AdminStatistics> {
  const response = await http.get<ApiResponse<AdminStatistics>>(
    '/admin/statistics/overview'
  )

  return response.data.data
}