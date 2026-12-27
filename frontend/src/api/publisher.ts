import http from './http'

import type {
  ApiResponse,
  PublisherPlugin,
  PublisherPluginVersion,
  PublisherDependency,
  PublisherClaim,
  PublisherRelation,
  HostVersionConfirmation,
  ReviewTask
} from '../types/api'

export interface PublisherPluginCreateRequest {
  name: string
  authorPrefix?: string
  packageName?: string
  repoUrl: string
  repoUrlNorm: string
  summary?: string
  description?: string
}

export interface PublisherPluginUpdateRequest {
  name: string
  authorPrefix?: string
  packageName?: string
  repoUrl: string
  repoUrlNorm: string
  summary?: string
  description?: string
}

export interface PublisherVersionCreateRequest {
  version: string
  packageVersion?: string
  releaseNotes?: string
  releaseDate?: string | null
  sourceUrl?: string
}

export interface PublisherDependencyCreateRequest {
  dependencyName: string
  rawConstraint: string
  sourceType: 'MANUAL'
  evidenceUrl?: string
}

export interface PublisherClaimCreateRequest {
  dshVersionId: number
  supportStatus: 'SUPPORTED' | 'UNSUPPORTED' | 'UNKNOWN'
  sourceType: 'MANUAL'
  evidenceUrl?: string
}

export interface PublisherClaimBatchRequest {
  dshVersionIds: number[]
  supportStatus: 'SUPPORTED' | 'UNSUPPORTED' | 'UNKNOWN'
  evidenceUrl?: string
}

export interface PublisherRelationCreateRequest {
  pluginVersionAId: number
  pluginVersionBId: number
  relationType: 'CONFLICT' | 'REQUIRES'
  description?: string
  evidenceUrl?: string
}

export interface HostVersionConfirmationResponseRequest {
  decision: 'SUPPORTED' | 'UNSUPPORTED' | 'DEFER'
  responseNote?: string
  evidenceUrl?: string
}

async function unwrap<T>(
  request: Promise<{ data: ApiResponse<T> }>
): Promise<T> {
  const response = await request
  return response.data.data
}

export function getMyPlugins(): Promise<PublisherPlugin[]> {
  return unwrap(
    http.get<ApiResponse<PublisherPlugin[]>>('/publisher/plugins')
  )
}

export function createPublisherPlugin(
  request: PublisherPluginCreateRequest
): Promise<PublisherPlugin> {
  return unwrap(
    http.post<ApiResponse<PublisherPlugin>>(
      '/publisher/plugins',
      request
    )
  )
}

/**
 * 修正本人 INSUFFICIENT 状态的插件。
 * 对应 E2-A：PUT /publisher/plugins/{pluginId}
 *
 * 修改后后端仍保持 INSUFFICIENT，需要另外调用 submitPublisherReview。
 */
export function updateInsufficientPublisherPlugin(
  pluginId: number,
  request: PublisherPluginUpdateRequest
): Promise<PublisherPlugin> {
  return unwrap(
    http.put<ApiResponse<PublisherPlugin>>(
      `/publisher/plugins/${pluginId}`,
      request
    )
  )
}

export function getPublisherVersions(
  pluginId: number
): Promise<PublisherPluginVersion[]> {
  return unwrap(
    http.get<ApiResponse<PublisherPluginVersion[]>>(
      `/publisher/plugins/${pluginId}/versions`
    )
  )
}

export function createPublisherVersion(
  pluginId: number,
  request: PublisherVersionCreateRequest
): Promise<PublisherPluginVersion> {
  return unwrap(
    http.post<ApiResponse<PublisherPluginVersion>>(
      `/publisher/plugins/${pluginId}/versions`,
      request
    )
  )
}

export function getPublisherDependencies(
  versionId: number
): Promise<PublisherDependency[]> {
  return unwrap(
    http.get<ApiResponse<PublisherDependency[]>>(
      `/publisher/plugin-versions/${versionId}/dependencies`
    )
  )
}

export function createPublisherDependency(
  versionId: number,
  request: PublisherDependencyCreateRequest
): Promise<PublisherDependency> {
  return unwrap(
    http.post<ApiResponse<PublisherDependency>>(
      `/publisher/plugin-versions/${versionId}/dependencies`,
      request
    )
  )
}

export function getPublisherClaims(
  versionId: number
): Promise<PublisherClaim[]> {
  return unwrap(
    http.get<ApiResponse<PublisherClaim[]>>(
      `/publisher/plugin-versions/${versionId}/claims`
    )
  )
}

/**
 * 新建声明，或者修正同一组合下 INSUFFICIENT 状态的声明。
 * E2-A 的 CompatibilityClaimService 会识别原有不足记录并更新原记录。
 */
export function createPublisherClaim(
  versionId: number,
  request: PublisherClaimCreateRequest
): Promise<PublisherClaim> {
  return unwrap(
    http.post<ApiResponse<PublisherClaim>>(
      `/publisher/plugin-versions/${versionId}/claims`,
      request
    )
  )
}

/**
 * 批量登记同一插件版本的多个宿主兼容性声明。
 *
 * 后端会为每条声明分别创建 CLAIM 审核任务，
 * 不需要前端再逐条调用 submitPublisherReview。
 */
export function createPublisherClaimsBatch(
  versionId: number,
  request: PublisherClaimBatchRequest
): Promise<PublisherClaim[]> {
  return unwrap(
    http.post<ApiResponse<PublisherClaim[]>>(
      `/publisher/plugin-versions/${versionId}/claims/batch`,
      request
    )
  )
}

export function getPublisherRelations(): Promise<PublisherRelation[]> {
  return unwrap(
    http.get<ApiResponse<PublisherRelation[]>>(
      '/publisher/relations'
    )
  )
}

/**
 * 新建人工关系，或者修正同一关系组合下 INSUFFICIENT 状态的关系。
 * E2-A 的 CompatibilityRelationService 会识别原有不足记录并更新原记录。
 */
export function createPublisherRelation(
  request: PublisherRelationCreateRequest
): Promise<PublisherRelation> {
  return unwrap(
    http.post<ApiResponse<PublisherRelation>>(
      '/publisher/relations',
      request
    )
  )
}

export function submitPublisherReview(
  targetType: 'PLUGIN' | 'CLAIM' | 'MANUAL_RELATION',
  targetId: number
): Promise<ReviewTask> {
  return unwrap(
    http.post<ApiResponse<ReviewTask>>(
      `/publisher/submit/${targetType}/${targetId}`
    )
  )
}

/**
 * 当前发布者自己的审核任务。
 *
 * 注意：这是 E2-B 所需的最小后端补充接口，
 * 需要后端实现 GET /api/v1/publisher/reviews，
 * 并且必须在服务端按 currentUser.userId 过滤。
 */
export function getPublisherReviewTasks(): Promise<ReviewTask[]> {
  return unwrap(
    http.get<ApiResponse<ReviewTask[]>>(
      '/publisher/reviews'
    )
  )
}

export function getHostVersionConfirmations():
  Promise<HostVersionConfirmation[]> {
  return unwrap(
    http.get<ApiResponse<HostVersionConfirmation[]>>(
      '/publisher/host-version-confirmations'
    )
  )
}

/**
 * 响应宿主新版本重新确认请求。
 *
 * SUPPORTED / UNSUPPORTED：
 *   创建 RECONFIRM 来源的兼容性声明，并提交审核。
 *
 * DEFER：
 *   暂不确认，保留请求以便之后再次响应。
 */
export function respondToHostVersionConfirmation(
  requestId: number,
  request: HostVersionConfirmationResponseRequest
): Promise<HostVersionConfirmation> {
  return unwrap(
    http.post<ApiResponse<HostVersionConfirmation>>(
      `/publisher/host-version-confirmations/${requestId}/response`,
      request
    )
  )
}
