export interface ApiResponse<T> {
  code: number
  message: string
  data: T
  traceId?: string
}

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first?: boolean
  last?: boolean
}

export interface ApiError {
  code?: number
  message: string
  traceId?: string
}

export interface DshVersion {
  id: number
  version: string
  channel: string
  releaseDate?: string
  sourceUrl?: string
  status: 'ACTIVE' | 'ARCHIVED'
}

export interface AdminStatistics {
  totalPlugins: number
  publishedPlugins: number
  activePluginVersions: number
  pendingReviewTasks: number
  verifiedCompatibilityClaims: number
  effectiveManualRelations: number
  totalCheckRecords: number
}
