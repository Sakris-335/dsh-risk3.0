import http from './http'

import type {
  ApiResponse,
  AuditLog,
  PageResponse,
  ReviewTask
} from '../types/api'

// 查询当前所有待审核任务。
// 后端当前只提供 PENDING 列表，不提供历史任务分页查询。
export async function getAdminReviewTasks(): Promise<ReviewTask[]> {
  const response = await http.get<ApiResponse<ReviewTask[]>>(
    '/admin/reviews'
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