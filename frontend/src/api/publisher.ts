import http from './http'

import type {
  ApiResponse,
  PublisherPlugin,
  PublisherPluginVersion,
  PublisherDependency,
  PublisherClaim,
  PublisherRelation,
  HostVersionConfirmation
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

export interface ReviewTask {
  id: number
  targetType: string
  targetId: number
  status: string
  comment?: string | null
  createdAt?: string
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

export function getPublisherRelations(): Promise<PublisherRelation[]> {
  return unwrap(
    http.get<ApiResponse<PublisherRelation[]>>(
      '/publisher/relations'
    )
  )
}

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
