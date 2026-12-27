import http from './http'

import type {
  ApiResponse,
  AuditLog,
  PageResponse,
  ReviewTask,
  ReviewTaskHistoryQuery
} from '../types/api'

// 查询当前待审核任务，保留原接口供其他页面或旧调用使用。
export async function getAdminReviewTasks(): Promise<ReviewTask[]> {
  const response = await http.get<ApiResponse<ReviewTask[]>>(
    '/admin/reviews'
  )

  return response.data.data
}

// 查询审核历史和全部状态任务，服务端分页。
export async function getAdminReviewHistory(
  query: ReviewTaskHistoryQuery = {}
): Promise<PageResponse<ReviewTask>> {
  const response = await http.get<ApiResponse<PageResponse<ReviewTask>>>(
    '/admin/reviews/history',
    {
      params: {
        page: query.page ?? 0,
        size: query.size ?? 10,
        ...(query.status ? { status: query.status } : {}),
        ...(query.targetType ? { targetType: query.targetType } : {}),
        ...(query.submitter?.trim()
          ? { submitter: query.submitter.trim() }
          : {}),
        ...(query.targetId !== undefined
          ? { targetId: query.targetId }
          : {})
      }
    }
  )

  return response.data.data
}

// 查询审核任务详情。
export async function getAdminReviewTaskDetail(
  taskId: number
): Promise<ReviewTask> {
  const response = await http.get<ApiResponse<ReviewTask>>(
    `/admin/reviews/${taskId}`
  )

  return response.data.data
}

// 审核通过。
export async function approveAdminReviewTask(
  taskId: number,
  comment?: string
): Promise<ReviewTask> {
  const response = await http.post<ApiResponse<ReviewTask>>(
    `/admin/reviews/${taskId}/approve`,
    { comment }
  )

  return response.data.data
}

// 驳回审核任务。
export async function rejectAdminReviewTask(
  taskId: number,
  comment?: string
): Promise<ReviewTask> {
  const response = await http.post<ApiResponse<ReviewTask>>(
    `/admin/reviews/${taskId}/reject`,
    { comment }
  )

  return response.data.data
}

// 标记材料不足：后端要求 comment 非空。
export async function markAdminReviewInsufficient(
  taskId: number,
  comment: string
): Promise<ReviewTask> {
  const response = await http.post<ApiResponse<ReviewTask>>(
    `/admin/reviews/${taskId}/insufficient`,
    { comment }
  )

  return response.data.data
}

export interface AuditLogQuery {
  page?: number
  size?: number
  operatorId?: number
  action?: string
  targetId?: number
  targetType?: string
  startTime?: string
  endTime?: string
}

// 审计日志分页查询。
export async function getAdminAuditLogs(
  query: AuditLogQuery = {}
): Promise<PageResponse<AuditLog>> {
  const response = await http.get<ApiResponse<PageResponse<AuditLog>>>(
    '/admin/audit-logs',
    {
      params: {
        page: query.page ?? 0,
        size: query.size ?? 10,
        ...(query.operatorId ? { operatorId: query.operatorId } : {}),
        ...(query.action ? { action: query.action } : {}),
        ...(query.targetId ? { targetId: query.targetId } : {}),
        ...(query.targetType ? { targetType: query.targetType } : {}),
        ...(query.startTime ? { startTime: query.startTime } : {}),
        ...(query.endTime ? { endTime: query.endTime } : {})
      }
    }
  )

  return response.data.data
}

/**
 * 撤销已审核通过的人工关系。
 *
 * 后端接口幂等：
 * 已经 REVOKED 的关系重复请求仍返回成功。
 */
export async function revokeAdminRelation(
  relationId: number
): Promise<void> {
  await http.post<ApiResponse<null>>(
    `/admin/relations/${relationId}/revoke`
  )
}
