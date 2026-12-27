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

/**
 * 已审核的公开宿主兼容声明。
 * 对应后端 PublicCompatibilityClaimResponse。
 */
export interface PublicCompatibilityClaim {
  id: number
  pluginVersionId: number
  pluginVersion: string
  dshVersionId: number
  dshVersion: string
  supportStatus: 'SUPPORTED' | 'UNSUPPORTED' | 'UNKNOWN'
  evidenceUrl?: string | null
  reviewedAt?: string | null
}

/**
 * 已审核的公开人工插件版本关系。
 * 对应后端 PublicCompatibilityRelationResponse。
 */
export interface PublicCompatibilityRelation {
  id: number
  relationType: 'CONFLICT' | 'REQUIRES'
  pluginVersionAId: number
  pluginAName: string
  pluginAVersion: string
  pluginVersionBId: number
  pluginBName: string
  pluginBVersion: string
  description?: string | null
  evidenceUrl?: string | null
  reviewedAt?: string | null
}

/**
 * 自动发现的公开冲突候选成员。
 * 对应后端 PublicConflictMemberResponse。
 */
export interface PublicConflictMember {
  pluginVersionId: number
  pluginName: string
  pluginVersion: string
  dependencyName: string
  rawConstraintSnapshot: string
  normalizedSnapshot?: string | null
}

/**
 * 已审核且满足公开条件的自动冲突候选。
 * 对应后端 PublicConflictCandidateResponse。
 */
export interface PublicConflictCandidate {
  id: number
  dependencyName: string
  conflictType: 'EMPTY_INTERSECTION' | string
  extractionType: 'REPRESENTATIVE_MUS' | string
  memberCount: number
  createdAt: string
  members: PublicConflictMember[]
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

  /** 已审核的公开宿主兼容声明 */
  compatibilityClaims: PublicCompatibilityClaim[]

  /** 已审核的公开人工互斥/依赖关系 */
  relations: PublicCompatibilityRelation[]

  /** 已审核且满足公开条件的自动冲突候选 */
  conflictCandidates: PublicConflictCandidate[]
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
  recordId: number | null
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
  status:
    | 'DRAFT'
    | 'PENDING'
    | 'PUBLISHED'
    | 'REJECTED'
    | 'DELISTED'
    | 'INSUFFICIENT'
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

export type MetadataImportBatchStatus =
  | 'PROCESSING'
  | 'COMPLETED'
  | 'PARTIAL'
  | 'FAILED'

export type ImportDetailStatus =
  | 'IMPORTED'
  | 'SKIPPED'
  | 'FAILED'

export interface MetadataImportBatch {
  batchId: number
  fileName: string
  fileFormat: 'CSV' | 'JSON'
  fileSha256?: string | null
  datasetVersion: string | null
  status: MetadataImportBatchStatus
  totalPlugins: number
  successCount: number
  skippedCount: number
  failedCount: number
  createdById?: number | null
  createdByUsername?: string | null
  startedAt: string
  finishedAt: string | null
}

/**
 * 插件组导入明细。
 * 对应后端 MetadataImportDetailResponse。
 */
export interface MetadataImportDetail {
  detailId: number
  batchId: number
  pluginId: number | null
  pluginKey: string | null
  pluginName: string | null
  recordNumber: number | null
  status: ImportDetailStatus
  errorCode: string | null
  fieldPath: string | null
  errorMessage: string | null
  createdAt: string
}

export type AnalysisRunStatus =
  | 'PENDING'
  | 'RUNNING'
  | 'COMPLETED'
  | 'PARTIAL'
  | 'FAILED'

export interface AnalysisRun {
  id: number
  datasetVersion: string
  importBatchId: number | null
  parserVersion: string
  algorithmVersion: string
  status: AnalysisRunStatus
  pluginCount: number
  dependencyCount: number
  unknownDependencyCount: number
  groupCount: number
  candidateCount: number
  durationMs: number | null
  errorSummary: string | null
  createdById: number | null
  createdAt: string
}

export interface AnalysisRunCreateRequest {
  importBatchId?: number
}

export type ConstraintConflictStatus =
  | 'PENDING'
  | 'VERIFIED'
  | 'REJECTED'
  | 'REVOKED'
  | 'INSUFFICIENT'

export interface ConstraintConflictSummary {
  id: number
  analysisRunId: number
  dependencyName: string
  conflictType: 'EMPTY_INTERSECTION' | string
  status: ConstraintConflictStatus
  extractionType: 'REPRESENTATIVE_MUS' | string
  memberCount: number
  createdAt: string
}

export interface ConstraintConflictMember {
  id: number
  pluginVersionId: number
  pluginName: string
  pluginVersion: string
  dependencyId: number
  dependencyName: string
  rawConstraintSnapshot: string
  normalizedSnapshot: string | null
}

export interface ConstraintConflict {
  id: number
  analysisRunId: number
  dependencyName: string
  conflictType: string
  status: ConstraintConflictStatus
  extractionType: string
  memberCount: number
  evidenceSnapshot: string | null
  reviewedById: number | null
  reviewedAt: string | null
  createdAt: string
  members: ConstraintConflictMember[]
}

export type ReviewTargetType =
  | 'PLUGIN'
  | 'CLAIM'
  | 'MANUAL_RELATION'
  | 'CONSTRAINT_CONFLICT'

export type ReviewTaskStatus =
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED'
  | 'INSUFFICIENT'

export interface ReviewTask {
  id: number
  targetType: ReviewTargetType
  targetId: number
  submitterId: number
  submitterUsername: string
  status: ReviewTaskStatus
  comment: string | null
  reviewerId: number | null
  reviewerUsername: string | null
  reviewedAt: string | null
  createdAt: string
}

/**
 * 审核历史分页查询参数。
 * page 从 0 开始，size 最大 50。
 */
export interface ReviewTaskHistoryQuery {
  page?: number
  size?: number
  status?: ReviewTaskStatus
  targetType?: ReviewTargetType
  submitter?: string
  targetId?: number
}

export interface AuditLog {
  id: number
  operatorId: number | null
  operatorUsername: string | null
  action: string
  targetType: string | null
  targetId: number | null
  detailSummary: string | null
  clientIp: string | null
  createdAt: string
}

/**
 * 公开生态与算法统计。
 * 对应后端 PublicConstraintStatisticsResponse。
 */
export interface PublicConstraintStatistics {
  generatedAt: string
  publishedPlugins: number
  activePluginVersions: number
  versionsWithHostCompatibilityClaims: number
  hostCompatibilityCoverageRate: number
  versionsWithParsedDependencies: number
  dependencyCoverageRate: number
  totalDependencyDeclarations: number
  parseStatusDistribution: StatisticsCountItem[]
  dependencyModuleDistribution: DependencyModuleCount[]
  verifiedConflictCandidates: number
  conflictTypeDistribution: StatisticsCountItem[]
  musSizeDistribution: StatisticsCountItem[]
  checkVerdictDistribution: StatisticsCountItem[]
  algorithmPerformance: AlgorithmPerformanceStatistics
  duplicatePluginNameGroups: DuplicatePluginNameGroup[]
}

export interface StatisticsCountItem {
  key: string
  count: number
}

export interface DependencyModuleCount {
  dependencyName: string
  pluginVersionCount: number
}

export interface DuplicatePluginNameGroup {
  pluginName: string
  pluginCount: number
}

export interface AlgorithmPerformanceStatistics {
  available: boolean
  sampledAt: string | null
  datasetVersion: string | null
  parserVersion: string | null
  algorithmVersion: string | null
  pluginCount: number
  parsedDependencyCount: number
  unknownDependencyCount: number
  solverInvocationCount: number
  generatedCandidateCount: number
  durationMs: number | null
}

export type AdminPluginStatus =
  | 'DRAFT'
  | 'PENDING'
  | 'PUBLISHED'
  | 'REJECTED'
  | 'DELISTED'
  | 'INSUFFICIENT'

/**
 * 管理员插件管理列表项。
 * 对应后端 AdminPluginResponse。
 */
export interface AdminPlugin {
  id: number
  name: string
  authorPrefix?: string | null
  packageName?: string | null
  repoUrl: string
  summary?: string | null
  publisherId: number | null
  publisherUsername: string | null
  publisherDisplayName: string | null
  status: AdminPluginStatus
  createdAt: string
  updatedAt: string
}
