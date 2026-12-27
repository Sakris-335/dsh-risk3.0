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
 *
 * 登录用户：
 * - Axios 自动携带 JWT。
 * - 后端保存检查记录。
 * - 返回 recordId 数字。
 *
 * 访客：
 * - 没有 token 时不携带 Authorization。
 * - 后端执行匿名计算，不保存检查记录。
 * - 返回 recordId: null。
 *
 * 注意：如果浏览器携带了失效 JWT，后端返回 401。
 * 前端不得删除 Authorization 后自动重试匿名请求。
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
 *
 * 仅供登录用户的持久化报告使用。
 * 不允许传入访客临时报告标识。
 */
export async function getCheckRecordDetail(
  recordId: number
): Promise<CheckRecordDetail> {
  if (!Number.isInteger(recordId) || recordId <= 0) {
    throw new Error('持久化检查记录 ID 必须为正整数')
  }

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
 *
 * 该接口只供登录用户使用，访客报告不进入历史列表。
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