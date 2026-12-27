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

export type AlgorithmStatus = 'SAT' | 'UNSAT' | 'UNKNOWN'

export type HostCompatibility =
  | 'SUPPORTED'
  | 'UNSUPPORTED'
  | 'UNKNOWN'

export type CheckVerdict =
  | 'SAT'
  | 'UNSAT'
  | 'MANUAL_MUTEX'
  | 'MIXED'
  | 'UNKNOWN'

export type FindingType =
  | 'CSP_UNSAT'
  | 'MUS_CONFLICT'
  | 'MANUAL_MUTEX'
  | 'HOST_UNSUPPORTED'
  | 'UNKNOWN'
  | 'PARSE_ERROR'

export type FindingSeverity = 'HIGH' | 'MEDIUM' | 'INFO'

/**
 * 后端 evidence 是按 findingType 返回的结构化证据。
 * 各类型字段不同，因此使用可选字段。
 */
export interface CheckFinding {
  findingType: FindingType
  dependencyName: string | null
  severity: FindingSeverity
  message: string
  evidence: {
    pluginVersionId?: number | string
    moduleName?: string
    constraint?: string

    relationId?: number
    pluginVersionAId?: number
    pluginVersionBId?: number
    description?: string
    evidenceUrl?: string | null

    claimId?: number
    supportStatus?: string
    reviewStatus?: string
    sourceType?: string
    reason?: string

    [key: string]: unknown
  }
}

export interface CombinationCheckRequest {
  dshVersionId: number
  pluginVersionIds: number[]
}

export interface CombinationCheckResult {
  recordId: number
  algorithmStatus: AlgorithmStatus
  hostCompatibility: HostCompatibility
  verdict: CheckVerdict
  message: string
  unknownReasons: string[]
  findings: CheckFinding[]
  durationMs: number
}

/**
 * 检查历史列表单条记录。
 * 对应后端 CheckRecordSummary。
 */
export interface CheckRecordSummary {
  recordId: number
  dshVersion: string
  pluginCount: number
  verdict: CheckVerdict
  algorithmVersion: string
  durationMs: number | null
  createdAt: string
}

export interface CheckRecordDetail {
  recordId: number
  dshVersion: string
  pluginCount: number
  verdict: CheckVerdict
  parserVersion: string
  algorithmVersion: string
  inputSnapshot: string
  constraintSnapshot: string
  durationMs: number
  createdAt: string
  items: CheckRecordPluginItem[]
  findings: CheckRecordFindingItem[]
}

export interface CheckRecordPluginItem {
  pluginVersionId: number
  pluginName: string
  pluginVersion: string
  packageVersion?: string | null
}

export interface CheckRecordFindingItem {
  findingType: FindingType
  dependencyName?: string | null
  severity: FindingSeverity
  evidenceSnapshot: string
  message: string
  createdAt: string
}

export interface CheckConstraintSnapshot {
  parserVersion?: string
  algorithmVersion?: string
  algorithmStatus?: AlgorithmStatus
  constraints?: Array<{
    pluginVersionId: string
    moduleName: string
    constraint: string | null
  }>
  dependencyUnknownReasons?: string[]
  hostCompatibility?: HostCompatibility
  hostFindings?: Array<{
    findingType: string
    message: string
    evidence?: Record<string, unknown>
  }>
}

export interface CheckInputSnapshot {
  userId?: number
  dshVersionId?: number
  dshVersion?: string
  pluginVersionIds?: number[]
  plugins?: Array<{
    pluginVersionId: number
    version: string
    pluginId: number
    pluginName: string
  }>
}

export interface PublisherPlugin {
  id: number
  name: string
  authorPrefix?: string | null
  packageName?: string | null
  repoUrl: string
  repoUrlNorm: string
  summary?: string | null
  description?: string | null
  status: 'DRAFT' | 'PENDING' | 'PUBLISHED' | 'REJECTED' | 'DELISTED'
  createdAt: string
  updatedAt: string
}

export interface PublisherPluginVersion {
  id: number
  pluginId: number
  version: string
  packageVersion?: string | null
  releaseNotes?: string | null
  releaseDate?: string | null
  sourceUrl?: string | null
  status: string
  createdAt: string
}

export interface PublisherDependency {
  id: number
  pluginVersionId: number
  dependencyName: string
  rawConstraint: string
  normalizedConstraint?: string | null
  parseStatus: string
  parserVersion?: string | null
  sourceType: string
  evidenceUrl?: string | null
  createdAt: string
  updatedAt: string
}

export interface PublisherClaim {
  id: number
  pluginVersionId: number
  dshVersionId: number
  supportStatus: 'SUPPORTED' | 'UNSUPPORTED' | 'UNKNOWN'
  sourceType: string
  evidenceUrl?: string | null
  reviewStatus: string
  createdAt: string
}

export interface PublisherRelation {
  id: number
  pluginVersionAId: number
  pluginVersionBId: number
  relationType: 'CONFLICT' | 'REQUIRES'
  description?: string | null
  evidenceUrl?: string | null
  source: string
  status: string
  createdAt: string
}

export interface HostVersionConfirmation {
  id: number
  dshVersionId: number
  dshVersion: string
  pluginId: number
  pluginName: string
  pluginVersionId: number
  pluginVersion: string
  publisherId: number
  publisherUsername: string
  status: string
  responseStatus?: string | null
  responseNote?: string | null
  evidenceUrl?: string | null
  compatibilityClaimId?: number | null
  claimReviewStatus?: string | null
  createdAt: string
  updatedAt: string
  respondedAt?: string | null
}

export type AdminUserRole = 'ADMIN' | 'PUBLISHER'

export type AdminUserStatus = 'ACTIVE' | 'DISABLED'

export interface AdminUser {
  id: number
  username: string
  displayName?: string | null
  role: AdminUserRole
  status: AdminUserStatus
  createdAt: string
  updatedAt: string
}
