import http from './http'

import type {
  AdminPlugin,
  AdminPluginStatus,
  ApiResponse,
  PageResponse
} from '../types/api'

export interface AdminPluginQuery {
  page?: number
  size?: number
  status?: AdminPluginStatus
  keyword?: string
}

// 管理员分页查询全部状态插件。
export async function getAdminPlugins(
  query: AdminPluginQuery = {}
): Promise<PageResponse<AdminPlugin>> {
  const response = await http.get<
    ApiResponse<PageResponse<AdminPlugin>>
  >('/admin/plugins', {
    params: {
      page: query.page ?? 0,
      size: query.size ?? 10,
      ...(query.status ? { status: query.status } : {}),
      ...(query.keyword?.trim()
        ? { keyword: query.keyword.trim() }
        : {})
    }
  })

  return response.data.data
}

// 下架或恢复插件。后端只允许 PUBLISHED <-> DELISTED。
export async function updateAdminPluginStatus(
  pluginId: number,
  status: 'PUBLISHED' | 'DELISTED'
): Promise<AdminPlugin> {
  const response = await http.patch<ApiResponse<AdminPlugin>>(
    `/admin/plugins/${pluginId}/status`,
    { status }
  )

  return response.data.data
}

// 转移插件归属到指定发布者。
export async function transferAdminPluginOwnership(
  pluginId: number,
  publisherId: number
): Promise<AdminPlugin> {
  const response = await http.put<ApiResponse<AdminPlugin>>(
    `/admin/plugins/${pluginId}/ownership`,
    { publisherId }
  )

  return response.data.data
}