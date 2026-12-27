import http from './http'

import type {
  ApiResponse,
  PublicConstraintStatistics
} from '../types/api'

/**
 * 查询公开生态与算法统计。
 *
 * 后端路由：GET /api/v1/stats/constraints
 * 该接口允许匿名访问。
 */
export async function getPublicConstraintStatistics(): Promise<PublicConstraintStatistics> {
  const response = await http.get<
    ApiResponse<PublicConstraintStatistics>
  >('/stats/constraints')

  return response.data.data
}
