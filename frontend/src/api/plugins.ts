import http from './http'

import type {
  ApiResponse,
  PageResponse,
  PublicPluginDependency,
  PublicPluginDetail,
  PublicPluginSummary,
  PublicStatistics
} from '../types/api'

export interface PluginSearchParams {
  keyword?: string
  name?: string
  authorPrefix?: string
  packageName?: string
  repoUrl?: string
  page?: number
  size?: number
}

// 公开插件分页检索
export async function searchPublicPlugins(
  params: PluginSearchParams
): Promise<PageResponse<PublicPluginSummary>> {
  const response = await http.get<
    ApiResponse<PageResponse<PublicPluginSummary>>
  >('/plugins', {
    params
  })

  return response.data.data
}

// 公开插件详情
export async function getPublicPluginDetail(
  pluginId: number
): Promise<PublicPluginDetail> {
  const response = await http.get<
    ApiResponse<PublicPluginDetail>
  >(`/plugins/${pluginId}`)

  return response.data.data
}

// 单独查询插件依赖声明
export async function getPublicPluginDependencies(
  pluginId: number
): Promise<PublicPluginDependency[]> {
  const response = await http.get<
    ApiResponse<PublicPluginDependency[]>
  >(`/plugins/${pluginId}/dependencies`)

  return response.data.data
}

// 公开生态统计
export async function getPublicStatistics(): Promise<PublicStatistics> {
  const response = await http.get<
    ApiResponse<PublicStatistics>
  >('/stats/overview')

  return response.data.data
}
