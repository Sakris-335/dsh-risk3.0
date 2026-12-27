import http from './http'

import type {
  ApiResponse,
  CheckRecordDetail,
  CheckRecordSummary,
  CombinationCheckRequest,
  CombinationCheckResult,
  DshVersion,
  PageResponse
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
 * ADMIN 可查询任意记录，其他角色只能查询本人记录。
 */
export async function getCheckRecordDetail(
  recordId: number
): Promise<CheckRecordDetail> {
  const response = await http.get<ApiResponse<CheckRecordDetail>>(
    `/check-records/${recordId}`
  )

  return response.data.data
}

/**
 * 分页查询检查历史。
 *
 * 后端规则：
 * - ADMIN：查询全部检查记录。
 * - 非 ADMIN：仅查询当前用户自己的检查记录。
 *
 * page 从 0 开始，size 最大为 100。
 */
export async function getCheckRecordPage(
  page = 0,
  size = 10
): Promise<PageResponse<CheckRecordSummary>> {
  const response = await http.get<
    ApiResponse<PageResponse<CheckRecordSummary>>
  >('/check-records', {
    params: {
      page,
      size
    }
  })

  return response.data.data
}
