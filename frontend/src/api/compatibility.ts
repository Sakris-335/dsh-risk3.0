import http from './http'

import type {
  ApiResponse,
  CheckRecordDetail,
  CombinationCheckRequest,
  CombinationCheckResult,
  DshVersion
} from '../types/api'

/**
 * 查询公开 ACTIVE 宿主版本。
 */
export async function getActiveDshVersions(): Promise<DshVersion[]> {
  const response = await http.get<ApiResponse<DshVersion[]>>(
    '/dsh-versions'
  )

  return response.data.data
}

/**
 * 提交组合兼容性检查。
 * 此接口需要登录，Axios 会自动携带 JWT。
 */
export async function submitCombinationCheck(
  request: CombinationCheckRequest
): Promise<CombinationCheckResult> {
  const response = await http.post<ApiResponse<CombinationCheckResult>>(
    '/compatibility/check',
    request
  )

  return response.data.data
}

/**
 * 查询本人检查记录详情。
 * ADMIN 可查询任意记录，PUBLISHER 只能查询本人记录。
 */
export async function getCheckRecordDetail(
  recordId: number
): Promise<CheckRecordDetail> {
  const response = await http.get<ApiResponse<CheckRecordDetail>>(
    `/check-records/${recordId}`
  )

  return response.data.data
}
