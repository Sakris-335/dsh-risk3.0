export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

export interface ApiError {
  code?: number
  message: string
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

export interface PublicPluginSummary {
  id: number
  name: string
  authorPrefix?: string | null
  packageName?: string | null
  summary?: string | null
  repoUrl: string
  updatedAt: string
}

export interface PublicPluginDependency {
  id: number
  pluginVersionId: number
  pluginVersion: string
  dependencyName: string
  rawConstraint: string
  normalizedConstraint?: string | null
  parseStatus: string
  parserVersion?: string | null
}

export interface PublicPluginVersion {
  id: number
  version: string
  packageVersion?: string | null
  releaseNotes?: string | null
  releaseDate?: string | null
  sourceUrl?: string | null
  createdAt: string
  dependencies: PublicPluginDependency[]
}

export interface PublicPluginDetail {
  id: number
  name: string
  authorPrefix?: string | null
  packageName?: string | null
  repoUrl: string
  summary?: string | null
  description?: string | null
  createdAt: string
  updatedAt: string
  versions: PublicPluginVersion[]
}

export interface PublicStatistics {
  publishedPlugins: number
  activePluginVersions: number
  verifiedCompatibilityClaims: number
  effectiveManualRelations: number
}