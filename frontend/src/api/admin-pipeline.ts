import http from './http'

import type {
  ApiResponse,
  PageResponse,
  MetadataImportBatch,
  MetadataImportDetail,
  MetadataImportBatchStatus,
  ImportDetailStatus,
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

/**
 * 分页查询导入批次历史。
 * page 从 0 开始，size 最大 50。
 */
export async function getMetadataImportBatches(
  page = 0,
  size = 10,
  status?: MetadataImportBatchStatus
): Promise<PageResponse<MetadataImportBatch>> {
  const response = await http.get<
    ApiResponse<PageResponse<MetadataImportBatch>>
  >('/admin/metadata-imports', {
    params: {
      page,
      size,
      ...(status ? { status } : {})
    }
  })

  return response.data.data
}

/**
 * 查询单个批次的元信息及汇总统计。
 */
export async function getMetadataImportBatch(
  batchId: number
): Promise<MetadataImportBatch> {
  const response = await http.get<ApiResponse<MetadataImportBatch>>(
    `/admin/metadata-imports/${batchId}`
  )

  return response.data.data
}

/**
 * 分页查询批次插件组明细。
 * status 可选：IMPORTED / SKIPPED / FAILED。
 */
export async function getMetadataImportDetails(
  batchId: number,
  page = 0,
  size = 10,
  status?: ImportDetailStatus
): Promise<PageResponse<MetadataImportDetail>> {
  const response = await http.get<
    ApiResponse<PageResponse<MetadataImportDetail>>
  >(`/admin/metadata-imports/${batchId}/details`, {
    params: {
      page,
      size,
      ...(status ? { status } : {})
    }
  })

  return response.data.data
}

export interface MetadataImportErrorDownload {
  blob: Blob
  fileName: string
}

/**
 * 下载批次失败明细。
 *
 * 请求复用现有 Axios 实例，由请求拦截器自动附加 Bearer Token。
 * 文件名只接受服务端约定的安全格式，不直接信任响应头中的任意文件名。
 */
export async function downloadMetadataImportErrors(
  batchId: number,
  format: 'csv' | 'json'
): Promise<MetadataImportErrorDownload> {
  const response = await http.get<Blob>(
    `/admin/metadata-imports/${batchId}/errors/export`,
    {
      params: { format },
      responseType: 'blob',
      timeout: 60000
    }
  )

  const fallbackName = `metadata-import-${batchId}-errors.${format}`
  const disposition = response.headers['content-disposition'] as
    | string
    | undefined

  let candidate = ''

  if (disposition) {
    const utf8Match = disposition.match(/filename\*\s*=\s*UTF-8''([^;]+)/i)
    const plainMatch = disposition.match(/filename\s*=\s*"?([^";]+)"?/i)
    const utf8Name = utf8Match?.[1]?.trim()
    const plainName = plainMatch?.[1]?.trim()

    try {
      candidate = utf8Name
        ? decodeURIComponent(utf8Name)
        : plainName || ''
    } catch {
      candidate = ''
    }
  }

  // 只接受本接口生成的文件名格式，避免路径字符或异常扩展名。
  const safePattern = new RegExp(
    `^metadata-import-${batchId}-errors\\.${format}$`,
    'i'
  )
  const fileName = safePattern.test(candidate)
    ? candidate
    : fallbackName

  return {
    blob: response.data,
    fileName
  }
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
