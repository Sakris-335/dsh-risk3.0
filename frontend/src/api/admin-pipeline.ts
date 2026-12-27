import http from './http'

import type {
  ApiResponse,
  PageResponse,
  MetadataImportBatch,
  AnalysisRun,
  AnalysisRunCreateRequest,
  ConstraintConflictSummary,
  ConstraintConflict,
  ReviewTask
} from '../types/api'

// 元数据上传：后端同步解析、校验并写入批次
export async function uploadMetadataFile(
  file: File
): Promise<MetadataImportBatch> {
  const formData = new FormData()
  formData.append('file', file)

  const response = await http.post<ApiResponse<MetadataImportBatch>>(
    '/admin/metadata-imports',
    formData,
    {
      timeout: 120000,
      headers: {
        'Content-Type': 'multipart/form-data'
      }
    }
  )

  return response.data.data
}

// 启动全量分析。
// importBatchId 不传：分析当前正式准入数据。
export async function startAnalysisRun(
  request: AnalysisRunCreateRequest = {}
): Promise<AnalysisRun> {
  const response = await http.post<ApiResponse<AnalysisRun>>(
    '/admin/analysis-runs',
    request
  )

  return response.data.data
}

export async function getAnalysisRuns(
  page = 0,
  size = 10
): Promise<PageResponse<AnalysisRun>> {
  const response = await http.get<
    ApiResponse<PageResponse<AnalysisRun>>
  >('/admin/analysis-runs', {
    params: { page, size }
  })

  return response.data.data
}

export async function getAnalysisRun(
  id: number
): Promise<AnalysisRun> {
  const response = await http.get<ApiResponse<AnalysisRun>>(
    `/admin/analysis-runs/${id}`
  )

  return response.data.data
}

export async function getConflictCandidates(
  runId: number,
  page = 0,
  size = 10,
  status?: string
): Promise<PageResponse<ConstraintConflictSummary>> {
  const response = await http.get<
    ApiResponse<PageResponse<ConstraintConflictSummary>>
  >(`/admin/analysis-runs/${runId}/conflicts`, {
    params: { page, size, ...(status ? { status } : {}) }
  })

  return response.data.data
}

export async function getConflictDetail(
  runId: number,
  conflictId: number
): Promise<ConstraintConflict> {
  const response = await http.get<ApiResponse<ConstraintConflict>>(
    `/admin/analysis-runs/${runId}/conflicts/${conflictId}`
  )

  return response.data.data
}

// 复用现有审核任务 API
export async function getPendingReviewTasks(): Promise<ReviewTask[]> {
  const response = await http.get<ApiResponse<ReviewTask[]>>(
    '/admin/reviews'
  )

  return response.data.data
}

export async function approveReviewTask(
  taskId: number,
  comment?: string
): Promise<ReviewTask> {
  const response = await http.post<ApiResponse<ReviewTask>>(
    `/admin/reviews/${taskId}/approve`,
    { comment }
  )

  return response.data.data
}

export async function rejectReviewTask(
  taskId: number,
  comment?: string
): Promise<ReviewTask> {
  const response = await http.post<ApiResponse<ReviewTask>>(
    `/admin/reviews/${taskId}/reject`,
    { comment }
  )

  return response.data.data
}
