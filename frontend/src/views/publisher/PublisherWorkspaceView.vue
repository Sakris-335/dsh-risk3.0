<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import { ApiHttpError } from '../../api/http'
import { getActiveDshVersions } from '../../api/compatibility'

import {
  createPublisherClaim,
  createPublisherClaimsBatch,
  createPublisherDependency,
  createPublisherPlugin,
  createPublisherRelation,
  createPublisherVersion,
  getHostVersionConfirmations,
  getMyPlugins,
  getPublisherClaims,
  getPublisherDependencies,
  getPublisherRelations,
  getPublisherReviewTasks,
  getPublisherVersions,
  respondToHostVersionConfirmation,
  submitPublisherReview,
  updateInsufficientPublisherPlugin
} from '../../api/publisher'

import type {
  DshVersion,
  PublisherPlugin,
  PublisherPluginVersion,
  PublisherDependency,
  PublisherClaim,
  PublisherRelation,
  HostVersionConfirmation,
  ReviewTask,
  ReviewTargetType
} from '../../types/api'

import type {
  PublisherClaimBatchRequest,
  PublisherPluginCreateRequest,
  PublisherPluginUpdateRequest,
  PublisherVersionCreateRequest
} from '../../api/publisher'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const saving = ref(false)
const errorMessage = ref('')

const plugins = ref<PublisherPlugin[]>([])
const versions = ref<PublisherPluginVersion[]>([])
const dependencies = ref<PublisherDependency[]>([])
const claims = ref<PublisherClaim[]>([])

// 所有本人插件版本的兼容性声明。
// 仅用于审核待办判断和跨版本任务定位，
// 当前页面仍然使用 claims 展示选中版本的声明。
const allClaims = ref<PublisherClaim[]>([])

const relations = ref<PublisherRelation[]>([])
const hostVersions = ref<DshVersion[]>([])
const reviewTasks = ref<ReviewTask[]>([])
const confirmations = ref<HostVersionConfirmation[]>([])

const selectedPluginId = ref<number | undefined>()
const selectedVersionId = ref<number | undefined>()

const allVersions = ref<Array<{
  id: number
  pluginId: number
  pluginName: string
  version: string
}>>([])

const pluginDialogVisible = ref(false)
const versionDialogVisible = ref(false)
const pluginEditId = ref<number | null>(null)

const pluginForm = ref<PublisherPluginCreateRequest>({
  name: '',
  authorPrefix: '',
  packageName: '',
  repoUrl: '',
  repoUrlNorm: '',
  summary: '',
  description: ''
})

const versionForm = ref<PublisherVersionCreateRequest>({
  version: '',
  packageVersion: '',
  releaseNotes: '',
  releaseDate: null,
  sourceUrl: ''
})

const dependencyForm = ref({
  dependencyName: '',
  rawConstraint: '',
  evidenceUrl: ''
})

const claimForm = ref({
  dshVersionIds: [] as number[],
  supportStatus: 'SUPPORTED' as
    'SUPPORTED' | 'UNSUPPORTED' | 'UNKNOWN',
  evidenceUrl: ''
})

const editingClaimId = ref<number | null>(null)

const relationForm = ref({
  pluginVersionAId: undefined as number | undefined,
  pluginVersionBId: undefined as number | undefined,
  relationType: 'CONFLICT' as 'CONFLICT' | 'REQUIRES',
  description: '',
  evidenceUrl: ''
})

const editingRelationId = ref<number | null>(null)

const tabs = [
  { name: 'overview', label: '工作台概览', path: '/publisher' },
  { name: 'plugins', label: '我的插件', path: '/publisher/plugins' },
  { name: 'versions', label: '版本管理', path: '/publisher/versions' },
  { name: 'dependencies', label: '依赖声明', path: '/publisher/dependencies' },
  { name: 'claims', label: '宿主兼容声明', path: '/publisher/claims' },
  { name: 'relations', label: '人工关系', path: '/publisher/relations' }
]

const activeTab = computed(() => {
  const found = tabs.find(item => item.path === route.path)
  return found?.name || 'overview'
})

const pendingPluginCount = computed(() =>
  plugins.value.filter(item => item.status === 'PENDING').length
)

const publishedPluginCount = computed(() =>
  plugins.value.filter(item => item.status === 'PUBLISHED').length
)

/**
 * 取得每个审核目标最新的审核任务。
 *
 * targetType + targetId 才是目标唯一标识。
 * 同一目标可能存在多条历史审核任务。
 */
const latestReviewTasks = computed(() => {
  const latest = new Map<string, ReviewTask>()

  for (const task of reviewTasks.value) {
    const key = `${task.targetType}:${task.targetId}`
    const previous = latest.get(key)

    if (!previous || task.id > previous.id) {
      latest.set(key, task)
    }
  }

  return latest
})

/**
 * 判断审核目标当前是否仍然处于材料不足状态。
 */
function isTargetCurrentlyInsufficient(task: ReviewTask): boolean {
  switch (task.targetType) {
    case 'PLUGIN': {
      const plugin = plugins.value.find(
        item => item.id === task.targetId
      )

      return plugin?.status === 'INSUFFICIENT'
    }

    case 'CLAIM': {
      const claim = allClaims.value.find(
        item => item.id === task.targetId
      )

      return claim?.reviewStatus === 'INSUFFICIENT'
    }

    case 'MANUAL_RELATION': {
      const relation = relations.value.find(
        item => item.id === task.targetId
      )

      return relation?.source === 'MANUAL'
        && relation.status === 'INSUFFICIENT'
    }

    case 'CONSTRAINT_CONFLICT':
      /*
       * 冲突候选没有发布者侧的直接编辑接口。
       * 使用该候选对应的最新审核任务进行判断。
       * 操作始终为等待管理员重新分析。
       */
      return true

    default:
      return false
  }
}

/**
 * 当前真正需要发布者处理的材料不足任务。
 *
 * 必须同时满足：
 * 1. 任务状态为 INSUFFICIENT；
 * 2. 任务是对应目标的最新审核任务；
 * 3. 目标当前仍然处于 INSUFFICIENT。
 *
 * 历史任务不会被删除，只是不再进入待办列表。
 */
const insufficientTasks = computed(() =>
  reviewTasks.value.filter(task => {
    if (task.status !== 'INSUFFICIENT') {
      return false
    }

    const key = `${task.targetType}:${task.targetId}`
    const latest = latestReviewTasks.value.get(key)

    if (!latest || latest.id !== task.id) {
      return false
    }

    return isTargetCurrentlyInsufficient(task)
  })
)

function showError(error: unknown, fallback: string) {
  if (error instanceof ApiHttpError) {
    if (error.status === 401) {
      errorMessage.value = '登录状态已失效，请重新登录。'
      ElMessage.error(errorMessage.value)
      router.replace({
        name: 'Login',
        query: { redirect: route.fullPath }
      })
      return
    }

    if (error.status === 403) {
      errorMessage.value = '当前账号没有发布者权限，请使用 PUBLISHER 账号登录。'
      ElMessage.error(errorMessage.value)
      return
    }

    if (error.status === 404) {
      errorMessage.value = '资源不存在或不属于当前发布者，无法访问。'
      ElMessage.error(errorMessage.value)
      return
    }

    errorMessage.value = error.message || fallback
    ElMessage.error(errorMessage.value)
    return
  }

  errorMessage.value = error instanceof Error
    ? error.message
    : fallback

  ElMessage.error(errorMessage.value)
}

function statusLabel(status: string): string {
  const labels: Record<string, string> = {
    DRAFT: '草稿',
    PENDING: '待审核',
    PUBLISHED: '已发布',
    REJECTED: '已驳回',
    DELISTED: '已下架',
    INSUFFICIENT: '需要补充',
    ACTIVE: '有效',
    VERIFIED: '审核通过',
    UNKNOWN: '未知',
    SUPPORTED: '支持',
    UNSUPPORTED: '不支持',
    SUCCESS: '解析成功',
    PARSED: '解析成功',
    FAILED: '解析失败',
    UNSUPPORTED_SYNTAX: '暂不支持的语法',
    CONFLICT: '互斥',
    REQUIRES: '依赖',
    APPROVED: '已通过'
  }

  return labels[status] || status || '—'
}

function statusType(status: string):
  'success' | 'warning' | 'danger' | 'info' {
  if (['PUBLISHED', 'VERIFIED', 'ACTIVE', 'PARSED', 'APPROVED'].includes(status)) {
    return 'success'
  }

  if (['PENDING', 'DRAFT', 'UNKNOWN'].includes(status)) {
    return 'warning'
  }

  if (['REJECTED', 'DELISTED', 'FAILED', 'UNSUPPORTED'].includes(status)) {
    return 'danger'
  }

  if (status === 'INSUFFICIENT') {
    return 'warning'
  }

  return 'info'
}

function targetTypeLabel(type: ReviewTargetType): string {
  const labels: Record<ReviewTargetType, string> = {
    PLUGIN: '插件',
    CLAIM: '兼容性声明',
    MANUAL_RELATION: '人工关系',
    CONSTRAINT_CONFLICT: '冲突候选'
  }

  return labels[type] ?? type
}

function formatTime(value: string | null | undefined): string {
  if (!value) return '—'

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value

  return date.toLocaleString()
}

function navigateTab(name: string | number) {
  const tab = tabs.find(item => item.name === String(name))
  if (tab) {
    router.push(tab.path)
  }
}

function normalizeRepoUrl(value: string): string {
  try {
    const url = new URL(value.trim())
    const pathname = url.pathname
      .replace(/\.git$/i, '')
      .replace(/\/+$/, '')

    return `${url.protocol}//${url.host.toLowerCase()}${pathname}`.toLowerCase()
  } catch {
    return value.trim().replace(/\/+$/, '').toLowerCase()
  }
}

function resetPluginForm() {
  pluginForm.value = {
    name: '',
    authorPrefix: '',
    packageName: '',
    repoUrl: '',
    repoUrlNorm: '',
    summary: '',
    description: ''
  }
  pluginEditId.value = null
}

function openCreatePlugin() {
  resetPluginForm()
  pluginDialogVisible.value = true
}

function openEditPlugin(plugin: PublisherPlugin) {
  if (plugin.status !== 'INSUFFICIENT') return

  pluginEditId.value = plugin.id
  pluginForm.value = {
    name: plugin.name,
    authorPrefix: plugin.authorPrefix || '',
    packageName: plugin.packageName || '',
    repoUrl: plugin.repoUrl,
    repoUrlNorm: plugin.repoUrlNorm,
    summary: plugin.summary || '',
    description: plugin.description || ''
  }
  pluginDialogVisible.value = true
}

async function loadPlugins() {
  loading.value = true
  errorMessage.value = ''

  try {
    plugins.value = await getMyPlugins()

    if (
      !selectedPluginId.value ||
      !plugins.value.some(item => item.id === selectedPluginId.value)
    ) {
      selectedPluginId.value = plugins.value[0]?.id
    }

    if (selectedPluginId.value) {
      await loadVersions(selectedPluginId.value)
    } else {
      versions.value = []
      selectedVersionId.value = undefined
      dependencies.value = []
      claims.value = []
    }

    await loadAllVersionChoices()
  } catch (error) {
    showError(error, '本人插件列表加载失败')
  } finally {
    loading.value = false
  }
}

async function loadVersions(pluginId: number) {
  versions.value = await getPublisherVersions(pluginId)

  if (
    !selectedVersionId.value ||
    !versions.value.some(item => item.id === selectedVersionId.value)
  ) {
    selectedVersionId.value = versions.value[0]?.id
  }

  if (selectedVersionId.value) {
    await loadVersionRecords(selectedVersionId.value)
  } else {
    dependencies.value = []
    claims.value = []
  }
}

async function loadVersionRecords(versionId: number) {
  const [dependencyResult, claimResult] = await Promise.all([
    getPublisherDependencies(versionId),
    getPublisherClaims(versionId)
  ])

  dependencies.value = dependencyResult
  claims.value = claimResult
}

async function loadAllVersionChoices() {
  const results = await Promise.all(
    plugins.value.map(async plugin => {
      const items = await getPublisherVersions(plugin.id)

      const claimResults = await Promise.all(
        items.map(version => getPublisherClaims(version.id))
      )

      return {
        versions: items.map(version => ({
          id: version.id,
          pluginId: plugin.id,
          pluginName: plugin.name,
          version: version.version
        })),
        claims: claimResults.flat()
      }
    })
  )

  allVersions.value = results.flatMap(item => item.versions)

  allClaims.value = results.flatMap(item => item.claims)
}

async function loadRelations() {
  relations.value = await getPublisherRelations()
}

async function loadHosts() {
  hostVersions.value = await getActiveDshVersions()
}

async function loadReviewTasks() {
  /*
   * 依赖 E2-B 增加的 GET /publisher/reviews。
   * 若后端尚未补接口，明确提示而不是伪造不足原因。
   */
  reviewTasks.value = await getPublisherReviewTasks()
}

async function loadConfirmations() {
  confirmations.value = await getHostVersionConfirmations()
}

async function selectPlugin(pluginId: number) {
  selectedPluginId.value = pluginId
  selectedVersionId.value = undefined

  try {
    await loadVersions(pluginId)
  } catch (error) {
    showError(error, '插件版本加载失败')
  }
}

async function selectPluginAndNavigate(pluginId: number) {
  await router.push('/publisher/versions')
  await selectPlugin(pluginId)
}

async function selectVersion(versionId: number) {
  selectedVersionId.value = versionId

  try {
    await loadVersionRecords(versionId)
  } catch (error) {
    showError(error, '版本声明信息加载失败')
  }
}

async function refreshWorkspace() {
  loading.value = true

  try {
    await Promise.all([
      loadPlugins(),
      loadRelations(),
      loadHosts(),
      loadReviewTasks(),
      loadConfirmations()
    ])
  } catch (error) {
    showError(
      error,
      '工作台刷新失败；请确认发布者审核任务查询接口已经部署'
    )
  } finally {
    loading.value = false
  }
}

async function submitReview(
  targetType: 'PLUGIN' | 'CLAIM' | 'MANUAL_RELATION',
  targetId: number
) {
  await submitPublisherReview(targetType, targetId)
}

async function savePlugin() {
  if (!pluginForm.value.name.trim() || !pluginForm.value.repoUrl.trim()) {
    ElMessage.warning('插件名称和仓库地址不能为空')
    return
  }

  saving.value = true

  try {
    const repoUrl = pluginForm.value.repoUrl.trim()
    const request: PublisherPluginUpdateRequest = {
      ...pluginForm.value,
      name: pluginForm.value.name.trim(),
      repoUrl,
      repoUrlNorm: normalizeRepoUrl(repoUrl)
    }

    if (pluginEditId.value !== null) {
      const pluginId = pluginEditId.value

      await updateInsufficientPublisherPlugin(pluginId, request)
      pluginDialogVisible.value = false
      resetPluginForm()

      ElMessage.success('插件资料已修正，状态仍为需要补充')

      try {
        await submitReview('PLUGIN', pluginId)
        ElMessage.success('插件已重新提交审核')
      } catch (error) {
        ElMessage.warning(
          error instanceof Error
            ? `资料已修正，但重新提交失败：${error.message}`
            : '资料已修正，请稍后重新提交审核'
        )
      }
    } else {
      const created = await createPublisherPlugin(request)

      pluginDialogVisible.value = false
      resetPluginForm()

      try {
        await submitReview('PLUGIN', created.id)
        ElMessage.success('插件登记成功，已提交审核')
      } catch (error) {
        ElMessage.warning(
          error instanceof Error
            ? `插件已创建，但提交审核失败：${error.message}`
            : '插件已创建，请在我的插件中手动提交审核'
        )
      }
    }

    await Promise.all([loadPlugins(), loadReviewTasks()])
  } catch (error) {
    showError(error, '插件资料保存失败')
  } finally {
    saving.value = false
  }
}

async function submitPluginForReview(plugin: PublisherPlugin) {
  if (plugin.status !== 'DRAFT' && plugin.status !== 'INSUFFICIENT') {
    ElMessage.warning('当前状态不允许提交审核')
    return
  }

  try {
    await submitReview('PLUGIN', plugin.id)
    ElMessage.success('插件已提交审核')
    await Promise.all([loadPlugins(), loadReviewTasks()])
  } catch (error) {
    showError(error, '插件审核提交失败')
  }
}

async function saveVersion() {
  if (!selectedPluginId.value) {
    ElMessage.warning('请先选择插件')
    return
  }

  if (!versionForm.value.version.trim()) {
    ElMessage.warning('插件版本号不能为空')
    return
  }

  saving.value = true

  try {
    await createPublisherVersion(selectedPluginId.value, {
      ...versionForm.value,
      version: versionForm.value.version.trim(),
      releaseDate: versionForm.value.releaseDate || null
    })

    versionDialogVisible.value = false
    versionForm.value = {
      version: '',
      packageVersion: '',
      releaseNotes: '',
      releaseDate: null,
      sourceUrl: ''
    }

    ElMessage.success('插件版本登记成功')
    await loadVersions(selectedPluginId.value)
    await loadAllVersionChoices()
  } catch (error) {
    showError(error, '插件版本登记失败')
  } finally {
    saving.value = false
  }
}

async function saveDependency() {
  if (!selectedVersionId.value) {
    ElMessage.warning('请先选择插件版本')
    return
  }

  if (
    !dependencyForm.value.dependencyName.trim() ||
    !dependencyForm.value.rawConstraint.trim()
  ) {
    ElMessage.warning('依赖名称和版本约束不能为空')
    return
  }

  saving.value = true

  try {
    await createPublisherDependency(selectedVersionId.value, {
      dependencyName: dependencyForm.value.dependencyName.trim(),
      rawConstraint: dependencyForm.value.rawConstraint.trim(),
      sourceType: 'MANUAL',
      evidenceUrl: dependencyForm.value.evidenceUrl.trim() || undefined
    })

    dependencyForm.value = {
      dependencyName: '',
      rawConstraint: '',
      evidenceUrl: ''
    }

    ElMessage.success('依赖声明登记成功')
    await loadVersionRecords(selectedVersionId.value)
  } catch (error) {
    showError(error, '依赖声明登记失败')
  } finally {
    saving.value = false
  }
}

function editInsufficientClaim(claim: PublisherClaim) {
  if (claim.reviewStatus !== 'INSUFFICIENT') return

  editingClaimId.value = claim.id
  claimForm.value = {
    dshVersionIds: [claim.dshVersionId],
    supportStatus: claim.supportStatus,
    evidenceUrl: claim.evidenceUrl || ''
  }

  ElMessage.info(`正在修正声明 #${claim.id}，保存后将重新提交原声明`)
}

function cancelClaimEdit() {
  editingClaimId.value = null
  claimForm.value = {
    dshVersionIds: [],
    supportStatus: 'SUPPORTED',
    evidenceUrl: ''
  }
}

async function saveClaim() {
  const versionId = selectedVersionId.value
  const dshVersionIds = claimForm.value.dshVersionIds

  if (!versionId || dshVersionIds.length === 0) {
    ElMessage.warning('请选择插件版本和至少一个 DSH 宿主版本')
    return
  }

  /*
   * INSUFFICIENT 修正必须更新原声明 ID，
   * 不允许将多条宿主声明混成一次修正。
   */
  if (
    editingClaimId.value !== null
    && dshVersionIds.length !== 1
  ) {
    ElMessage.warning('修正已有声明时只能选择原宿主版本')
    return
  }

  saving.value = true

  try {
    const evidenceUrl =
      claimForm.value.evidenceUrl.trim() || undefined

    if (editingClaimId.value !== null) {
      const saved = await createPublisherClaim(versionId, {
        dshVersionId: dshVersionIds[0]!,
        supportStatus: claimForm.value.supportStatus,
        sourceType: 'MANUAL',
        evidenceUrl
      })

      await submitReview('CLAIM', saved.id)

      ElMessage.success('原兼容性声明已修正并重新提交')
    } else {
      const request: PublisherClaimBatchRequest = {
        dshVersionIds,
        supportStatus: claimForm.value.supportStatus,
        evidenceUrl
      }

      const savedClaims = await createPublisherClaimsBatch(
        versionId,
        request
      )

      ElMessage.success(
        `已创建 ${savedClaims.length} 条兼容性声明，并分别提交审核`
      )
    }

    cancelClaimEdit()

    await Promise.all([
      loadVersionRecords(versionId),
      loadReviewTasks(),
      loadAllVersionChoices()
    ])
  } catch (error) {
    showError(error, '兼容性声明提交失败')

    await loadVersionRecords(versionId).catch(() => undefined)
  } finally {
    saving.value = false
  }
}

function editInsufficientRelation(relation: PublisherRelation) {
  if (relation.status !== 'INSUFFICIENT' || relation.source !== 'MANUAL') {
    return
  }

  editingRelationId.value = relation.id
  relationForm.value = {
    pluginVersionAId: relation.pluginVersionAId,
    pluginVersionBId: relation.pluginVersionBId,
    relationType: relation.relationType,
    description: relation.description || '',
    evidenceUrl: relation.evidenceUrl || ''
  }

  ElMessage.info(`正在修正人工关系 #${relation.id}，保存后将重新提交原关系`)
}

function cancelRelationEdit() {
  editingRelationId.value = null
  relationForm.value = {
    pluginVersionAId: undefined,
    pluginVersionBId: undefined,
    relationType: 'CONFLICT',
    description: '',
    evidenceUrl: ''
  }
}

async function saveRelation() {
  const a = relationForm.value.pluginVersionAId
  const b = relationForm.value.pluginVersionBId

  if (!a || !b) {
    ElMessage.warning('请选择两个插件版本')
    return
  }

  if (a === b) {
    ElMessage.warning('不能将同一个插件版本与自身建立关系')
    return
  }

  saving.value = true

  try {
    const saved = await createPublisherRelation({
      pluginVersionAId: a,
      pluginVersionBId: b,
      relationType: relationForm.value.relationType,
      description: relationForm.value.description.trim() || undefined,
      evidenceUrl: relationForm.value.evidenceUrl.trim() || undefined
    })

    await submitReview('MANUAL_RELATION', saved.id)

    ElMessage.success(
      editingRelationId.value !== null
        ? '原人工关系已修正并重新提交'
        : '人工关系已提交审核'
    )

    cancelRelationEdit()
    await Promise.all([loadRelations(), loadReviewTasks()])
  } catch (error) {
    showError(error, '人工关系提交失败')
    await loadRelations().catch(() => undefined)
  } finally {
    saving.value = false
  }
}

function insufficientReason(task: ReviewTask): string {
  return task.comment?.trim() || '审核人未提供具体说明，请联系管理员确认。'
}

function taskTargetName(task: ReviewTask): string {
  return `${targetTypeLabel(task.targetType)} #${task.targetId}`
}

async function goToTaskCorrection(task: ReviewTask) {
  if (task.status !== 'INSUFFICIENT') return

  if (task.targetType === 'PLUGIN') {
    const plugin = plugins.value.find(item => item.id === task.targetId)

    if (!plugin) {
      ElMessage.warning('未找到对应插件，请刷新工作台')
      return
    }

    await router.push('/publisher/plugins')
    openEditPlugin(plugin)
    return
  }

  if (task.targetType === 'CLAIM') {
    const claim = allClaims.value.find(
      item => item.id === task.targetId
    )

    if (!claim) {
      ElMessage.warning('未找到对应兼容性声明，请刷新工作台')
      return
    }

    const version = allVersions.value.find(
      item => item.id === claim.pluginVersionId
    )

    if (!version) {
      ElMessage.warning('未找到声明所属插件版本')
      return
    }

    await router.push('/publisher/claims')
    await selectPlugin(version.pluginId)
    await selectVersion(version.id)
    editInsufficientClaim(claim)
    return
  }

  if (task.targetType === 'MANUAL_RELATION') {
    const relation = relations.value.find(item => item.id === task.targetId)

    if (!relation) {
      await router.push('/publisher/relations')
      ElMessage.info('请在人工关系列表中定位该关系后进行修正')
      return
    }

    await router.push('/publisher/relations')
    editInsufficientRelation(relation)
    return
  }

  ElMessage.info('冲突候选由管理员重新分析生成，发布者不能直接编辑该候选。')
}

async function respondConfirmation(
  item: HostVersionConfirmation,
  decision: 'SUPPORTED' | 'UNSUPPORTED' | 'DEFER'
) {
  let responseNote = ''

  if (decision !== 'DEFER') {
    try {
      const result = await ElMessageBox.prompt(
        '可以填写重新确认说明。',
        decision === 'SUPPORTED' ? '确认支持' : '确认不支持',
        {
          inputType: 'textarea',
          inputPlaceholder: '响应说明（选填）',
          confirmButtonText: '确认提交',
          cancelButtonText: '取消'
        }
      )

      responseNote = result.value.trim()
    } catch {
      return
    }
  } else {
    try {
      await ElMessageBox.confirm(
        '确定暂不响应该宿主版本确认请求吗？',
        '暂缓响应',
        { type: 'warning' }
      )
    } catch {
      return
    }
  }

  saving.value = true

  try {
    await respondToHostVersionConfirmation(item.id, {
      decision,
      responseNote: responseNote || undefined
    })

    ElMessage.success(
      decision === 'DEFER'
        ? '已暂缓响应'
        : '宿主版本确认响应已提交'
    )

    await Promise.all([
      loadConfirmations(),
      loadReviewTasks()
    ])

    if (selectedVersionId.value) {
      await loadVersionRecords(selectedVersionId.value)
    }
  } catch (error) {
    showError(error, '宿主版本确认响应失败')
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  refreshWorkspace()
})
</script>

<template>
  <div class="publisher-page">
    <section class="page-heading">
      <div>
        <h1>发布者工作台</h1>
        <p>
          管理本人登记的插件、版本、依赖约束、宿主兼容性声明和人工关系。
          所有提交均由服务端执行归属校验和业务状态校验。
        </p>
      </div>

      <el-button :loading="loading" @click="refreshWorkspace">
        刷新数据
      </el-button>
    </section>

    <el-alert
      v-if="errorMessage"
      type="error"
      :closable="false"
      show-icon
      :title="errorMessage"
    />

    <el-tabs
      :model-value="activeTab"
      type="border-card"
      @tab-change="navigateTab"
    >
      <el-tab-pane
        v-for="tab in tabs"
        :key="tab.name"
        :name="tab.name"
        :label="tab.label"
      />
    </el-tabs>

    <el-card
      v-if="insufficientTasks.length > 0"
      shadow="never"
      class="insufficient-card"
    >
      <template #header>
        <div class="card-header">
          <strong>需要补充的材料</strong>
          <el-tag type="warning">
            {{ insufficientTasks.length }} 项待修正
          </el-tag>
        </div>
      </template>

      <el-table :data="insufficientTasks" stripe row-key="id">
        <el-table-column prop="id" label="任务 ID" width="90" />

        <el-table-column label="目标" min-width="150">
          <template #default="{ row }">
            {{ taskTargetName(row) }}
          </template>
        </el-table-column>

        <el-table-column label="不足原因 / 审核意见" min-width="260">
          <template #default="{ row }">
            <span class="reason-text">
              {{ insufficientReason(row) }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="审核时间" min-width="170">
          <template #default="{ row }">
            {{ formatTime(row.reviewedAt) }}
          </template>
        </el-table-column>

        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.targetType !== 'CONSTRAINT_CONFLICT'"
              link
              type="primary"
              @click="goToTaskCorrection(row)"
            >
              修正并重新提交
            </el-button>
            <span v-else class="muted">等待重新分析</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <template v-if="activeTab === 'overview'">
      <el-row :gutter="16">
        <el-col :xs="24" :sm="8">
          <el-card shadow="never">
            <div class="metric-label">我的插件</div>
            <div class="metric-value">{{ plugins.length }}</div>
          </el-card>
        </el-col>
        <el-col :xs="24" :sm="8">
          <el-card shadow="never">
            <div class="metric-label">待审核插件</div>
            <div class="metric-value">{{ pendingPluginCount }}</div>
          </el-card>
        </el-col>
        <el-col :xs="24" :sm="8">
          <el-card shadow="never">
            <div class="metric-label">已发布插件</div>
            <div class="metric-value">{{ publishedPluginCount }}</div>
          </el-card>
        </el-col>
      </el-row>

      <el-card shadow="never" class="section-card">
        <template #header>
          <strong>发布者操作指引</strong>
        </template>
        <el-steps :active="1" finish-status="success" simple>
          <el-step title="登记插件" />
          <el-step title="提交插件审核" />
          <el-step title="登记插件版本" />
          <el-step title="补充依赖与兼容声明" />
          <el-step title="提交声明审核" />
        </el-steps>
        <p class="muted">
          插件主体审核通过后才会公开展示。依赖解析状态由后端解析器生成，
          未知或解析失败不会被前端当作兼容。
        </p>
        <el-button type="primary" @click="navigateTab('plugins')">
          管理我的插件
        </el-button>
      </el-card>

      <el-card
        v-if="confirmations.length > 0"
        shadow="never"
        class="section-card"
      >
        <template #header>
          <strong>宿主新版本重新确认</strong>
        </template>

        <el-table :data="confirmations" stripe>
          <el-table-column prop="pluginName" label="插件" min-width="140" />
          <el-table-column prop="pluginVersion" label="插件版本" width="120" />
          <el-table-column prop="dshVersion" label="宿主版本" width="120" />
          <el-table-column prop="status" label="请求状态" width="120" />
          <el-table-column label="操作" min-width="230">
            <template #default="{ row }">
              <el-button
                size="small"
                type="success"
                :disabled="row.status !== 'PENDING'"
                @click="respondConfirmation(row, 'SUPPORTED')"
              >
                确认支持
              </el-button>
              <el-button
                size="small"
                type="danger"
                plain
                :disabled="row.status !== 'PENDING'"
                @click="respondConfirmation(row, 'UNSUPPORTED')"
              >
                确认不支持
              </el-button>
              <el-button
                size="small"
                :disabled="row.status !== 'PENDING'"
                @click="respondConfirmation(row, 'DEFER')"
              >
                暂缓
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </template>

    <template v-else-if="activeTab === 'plugins'">
      <el-card shadow="never" class="section-card">
        <template #header>
          <div class="card-header">
            <strong>我的插件</strong>
            <el-button type="primary" @click="openCreatePlugin">
              登记新插件
            </el-button>
          </div>
        </template>

        <el-table v-loading="loading" :data="plugins" stripe>
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column prop="name" label="插件名称" min-width="160" />
          <el-table-column prop="authorPrefix" label="作者前缀" min-width="120" />
          <el-table-column prop="packageName" label="包名" min-width="150" />

          <el-table-column label="状态" width="120">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" effect="plain">
                {{ statusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="更新时间" min-width="170">
            <template #default="{ row }">
              {{ formatTime(row.updatedAt) }}
            </template>
          </el-table-column>

          <el-table-column label="操作" width="210" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.status === 'DRAFT'"
                link
                type="primary"
                @click="submitPluginForReview(row)"
              >
                提交审核
              </el-button>

              <el-button
                v-if="row.status === 'INSUFFICIENT'"
                link
                type="warning"
                @click="openEditPlugin(row)"
              >
                修正资料
              </el-button>

              <el-button
                link
                @click="selectPluginAndNavigate(row.id)"
              >
                版本管理
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-empty
          v-if="!loading && plugins.length === 0"
          description="还没有登记插件"
        >
          <el-button type="primary" @click="openCreatePlugin">
            登记第一个插件
          </el-button>
        </el-empty>
      </el-card>
    </template>

    <template v-else-if="activeTab === 'versions'">
      <el-card shadow="never" class="section-card">
        <template #header>
          <div class="card-header">
            <strong>插件版本管理</strong>
            <el-button
              type="primary"
              :disabled="!selectedPluginId"
              @click="versionDialogVisible = true"
            >
              登记新版本
            </el-button>
          </div>
        </template>

        <el-form inline>
          <el-form-item label="选择插件">
            <el-select
              :model-value="selectedPluginId"
              placeholder="请选择本人插件"
              @change="selectPlugin"
            >
              <el-option
                v-for="plugin in plugins"
                :key="plugin.id"
                :label="`${plugin.name}（${statusLabel(plugin.status)}）`"
                :value="plugin.id"
              />
            </el-select>
          </el-form-item>
        </el-form>

        <el-table :data="versions" stripe>
          <el-table-column prop="id" label="版本 ID" width="100" />
          <el-table-column prop="version" label="版本号" min-width="120" />
          <el-table-column prop="packageVersion" label="包版本" min-width="120" />
          <el-table-column prop="releaseDate" label="发布日期" min-width="120" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" effect="plain">
                {{ statusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" min-width="170">
            <template #default="{ row }">
              {{ formatTime(row.createdAt) }}
            </template>
          </el-table-column>
        </el-table>

        <el-empty
          v-if="selectedPluginId && versions.length === 0"
          description="该插件暂无版本"
        />
      </el-card>
    </template>

    <template v-else-if="activeTab === 'dependencies'">
      <el-card shadow="never" class="section-card">
        <template #header>
          <strong>依赖约束登记</strong>
        </template>

        <el-form inline>
          <el-form-item label="插件">
            <el-select
              :model-value="selectedPluginId"
              placeholder="选择插件"
              @change="selectPlugin"
            >
              <el-option
                v-for="plugin in plugins"
                :key="plugin.id"
                :label="plugin.name"
                :value="plugin.id"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="插件版本">
            <el-select
              :model-value="selectedVersionId"
              placeholder="选择版本"
              @change="selectVersion"
            >
              <el-option
                v-for="version in versions"
                :key="version.id"
                :label="version.version"
                :value="version.id"
              />
            </el-select>
          </el-form-item>
        </el-form>

        <el-form label-width="120px" class="entry-form">
          <el-form-item label="依赖模块名称">
            <el-input v-model="dependencyForm.dependencyName" maxlength="200" />
          </el-form-item>

          <el-form-item label="原始版本约束">
            <el-input
              v-model="dependencyForm.rawConstraint"
              maxlength="500"
              placeholder="例如：^1.2.0、>=2.0.0 <3.0.0"
            />
          </el-form-item>

          <el-form-item label="证据地址">
            <el-input v-model="dependencyForm.evidenceUrl" maxlength="500" />
          </el-form-item>

          <el-form-item>
            <el-button
              type="primary"
              :loading="saving"
              :disabled="!selectedVersionId"
              @click="saveDependency"
            >
              登记依赖
            </el-button>
          </el-form-item>
        </el-form>

        <el-table :data="dependencies" stripe>
          <el-table-column prop="dependencyName" label="依赖模块" min-width="160" />
          <el-table-column prop="rawConstraint" label="原始约束" min-width="180" />
          <el-table-column prop="normalizedConstraint" label="规范化约束" min-width="180" />

          <el-table-column label="解析状态" width="130">
            <template #default="{ row }">
              <el-tag :type="statusType(row.parseStatus)" effect="plain">
                {{ statusLabel(row.parseStatus) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column prop="parserVersion" label="解析器版本" width="130" />
        </el-table>

        <el-empty
          v-if="selectedVersionId && dependencies.length === 0"
          description="该版本还没有登记依赖"
        />
      </el-card>
    </template>

    <template v-else-if="activeTab === 'claims'">
      <el-card shadow="never" class="section-card">
        <template #header>
          <strong>宿主兼容性声明</strong>
        </template>

        <el-form inline>
          <el-form-item label="插件">
            <el-select
              :model-value="selectedPluginId"
              placeholder="选择插件"
              @change="selectPlugin"
            >
              <el-option
                v-for="plugin in plugins"
                :key="plugin.id"
                :label="plugin.name"
                :value="plugin.id"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="插件版本">
            <el-select
              :model-value="selectedVersionId"
              placeholder="选择版本"
              @change="selectVersion"
            >
              <el-option
                v-for="version in versions"
                :key="version.id"
                :label="version.version"
                :value="version.id"
              />
            </el-select>
          </el-form-item>
        </el-form>

        <el-alert
          v-if="editingClaimId !== null"
          type="warning"
          :closable="false"
          class="edit-alert"
          :title="`正在修正声明 #${editingClaimId}。保存后将更新原不足记录，并重新提交原声明 ID。`"
        />

        <el-form label-width="120px" class="entry-form">
          <el-form-item label="DSH 宿主版本">
            <el-select
              v-model="claimForm.dshVersionIds"
              multiple
              filterable
              clearable
              collapse-tags
              collapse-tags-tooltip
              :disabled="editingClaimId !== null"
              placeholder="选择一个或多个 ACTIVE 宿主版本"
              style="width: 100%"
            >
              <el-option
                v-for="host in hostVersions"
                :key="host.id"
                :label="`${host.version} · ${host.channel}`"
                :value="host.id"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="兼容性结论">
            <el-select v-model="claimForm.supportStatus">
              <el-option label="支持" value="SUPPORTED" />
              <el-option label="不支持" value="UNSUPPORTED" />
              <el-option label="未知" value="UNKNOWN" />
            </el-select>
          </el-form-item>

          <el-form-item label="证据地址">
            <el-input v-model="claimForm.evidenceUrl" maxlength="500" />
          </el-form-item>

          <el-form-item>
            <el-button
              type="primary"
              :loading="saving"
              :disabled="
                !selectedVersionId ||
                claimForm.dshVersionIds.length === 0
              "
              @click="saveClaim"
            >
              {{
                editingClaimId !== null
                  ? '保存修正并重新提交'
                  : `批量提交 ${claimForm.dshVersionIds.length} 条声明`
              }}
            </el-button>

            <el-button
              v-if="editingClaimId !== null"
              @click="cancelClaimEdit"
            >
              取消修正
            </el-button>
          </el-form-item>
        </el-form>

        <el-table :data="claims" stripe>
          <el-table-column prop="id" label="声明 ID" width="90" />
          <el-table-column prop="dshVersionId" label="宿主版本 ID" width="120" />

          <el-table-column label="声明结论" width="120">
            <template #default="{ row }">
              {{ statusLabel(row.supportStatus) }}
            </template>
          </el-table-column>

          <el-table-column label="审核状态" width="130">
            <template #default="{ row }">
              <el-tag :type="statusType(row.reviewStatus)" effect="plain">
                {{ statusLabel(row.reviewStatus) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column prop="evidenceUrl" label="证据地址" min-width="200" />
          <el-table-column label="提交时间" min-width="170">
            <template #default="{ row }">
              {{ formatTime(row.createdAt) }}
            </template>
          </el-table-column>

          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.reviewStatus === 'INSUFFICIENT'"
                link
                type="warning"
                @click="editInsufficientClaim(row)"
              >
                修正并重提
              </el-button>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>

        <el-empty
          v-if="selectedVersionId && claims.length === 0"
          description="该版本还没有宿主兼容性声明"
        />
      </el-card>
    </template>

    <template v-else-if="activeTab === 'relations'">
      <el-card shadow="never" class="section-card">
        <template #header>
          <strong>人工关系提交</strong>
        </template>

        <el-alert
          type="info"
          :closable="false"
          title="关系双方的插件版本均须属于当前发布者。只有审核通过的 MANUAL 关系才参与正式组合检查。"
        />

        <el-alert
          v-if="editingRelationId !== null"
          type="warning"
          :closable="false"
          class="edit-alert"
          :title="`正在修正人工关系 #${editingRelationId}。保存后将更新原不足记录，并重新提交原关系 ID。`"
        />

        <el-form label-width="130px" class="entry-form">
          <el-form-item label="插件版本 A">
            <el-select
              v-model="relationForm.pluginVersionAId"
              filterable
              placeholder="选择本人插件版本"
            >
              <el-option
                v-for="version in allVersions"
                :key="version.id"
                :label="`${version.pluginName} · ${version.version}`"
                :value="version.id"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="插件版本 B">
            <el-select
              v-model="relationForm.pluginVersionBId"
              filterable
              placeholder="选择另一个本人插件版本"
            >
              <el-option
                v-for="version in allVersions"
                :key="version.id"
                :label="`${version.pluginName} · ${version.version}`"
                :value="version.id"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="关系类型">
            <el-select v-model="relationForm.relationType">
              <el-option label="互斥（不能同时使用）" value="CONFLICT" />
              <el-option label="依赖关系（仅登记）" value="REQUIRES" />
            </el-select>
          </el-form-item>

          <el-form-item label="关系说明">
            <el-input
              v-model="relationForm.description"
              type="textarea"
              :rows="3"
              maxlength="2000"
            />
          </el-form-item>

          <el-form-item label="证据地址">
            <el-input v-model="relationForm.evidenceUrl" maxlength="500" />
          </el-form-item>

          <el-form-item>
            <el-button
              type="primary"
              :loading="saving"
              :disabled="allVersions.length < 2"
              @click="saveRelation"
            >
              {{ editingRelationId !== null ? '保存修正并重新提交' : '提交关系并申请审核' }}
            </el-button>

            <el-button
              v-if="editingRelationId !== null"
              @click="cancelRelationEdit"
            >
              取消修正
            </el-button>
          </el-form-item>
        </el-form>

        <el-table :data="relations" stripe>
          <el-table-column prop="id" label="关系 ID" width="90" />
          <el-table-column prop="pluginVersionAId" label="版本 A ID" width="110" />
          <el-table-column prop="pluginVersionBId" label="版本 B ID" width="110" />

          <el-table-column label="关系类型" width="120">
            <template #default="{ row }">
              {{ statusLabel(row.relationType) }}
            </template>
          </el-table-column>

          <el-table-column label="审核状态" width="120">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" effect="plain">
                {{ statusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column prop="description" label="关系说明" min-width="180" />
          <el-table-column prop="evidenceUrl" label="证据地址" min-width="180" />

          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.status === 'INSUFFICIENT' && row.source === 'MANUAL'"
                link
                type="warning"
                @click="editInsufficientRelation(row)"
              >
                修正并重提
              </el-button>
              <span v-else class="muted">—</span>
            </template>
          </el-table-column>
        </el-table>

        <el-empty
          v-if="relations.length === 0"
          description="还没有提交人工关系"
        />
      </el-card>
    </template>

    <el-dialog
      v-model="pluginDialogVisible"
      :title="pluginEditId !== null ? '修正不足插件资料' : '登记新插件'"
      width="620px"
      destroy-on-close
      @closed="resetPluginForm"
    >
      <el-form label-width="110px">
        <el-form-item label="插件名称" required>
          <el-input v-model="pluginForm.name" maxlength="150" />
        </el-form-item>

        <el-form-item label="作者前缀">
          <el-input v-model="pluginForm.authorPrefix" maxlength="100" />
        </el-form-item>

        <el-form-item label="包名">
          <el-input v-model="pluginForm.packageName" maxlength="200" />
        </el-form-item>

        <el-form-item label="仓库地址" required>
          <el-input v-model="pluginForm.repoUrl" maxlength="500" />
        </el-form-item>

        <el-form-item label="插件摘要">
          <el-input v-model="pluginForm.summary" maxlength="500" />
        </el-form-item>

        <el-form-item label="详细说明">
          <el-input
            v-model="pluginForm.description"
            type="textarea"
            :rows="4"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="pluginDialogVisible = false">
          取消
        </el-button>

        <el-button
          type="primary"
          :loading="saving"
          @click="savePlugin"
        >
          {{ pluginEditId !== null ? '保存修正并重新提交' : '创建并提交审核' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="versionDialogVisible"
      title="登记插件版本"
      width="620px"
      destroy-on-close
    >
      <el-form label-width="110px">
        <el-form-item label="版本号" required>
          <el-input v-model="versionForm.version" maxlength="80" />
        </el-form-item>

        <el-form-item label="包版本">
          <el-input v-model="versionForm.packageVersion" maxlength="80" />
        </el-form-item>

        <el-form-item label="发布日期">
          <el-date-picker
            v-model="versionForm.releaseDate"
            value-format="YYYY-MM-DD"
            type="date"
            placeholder="选择发布日期"
          />
        </el-form-item>

        <el-form-item label="来源地址">
          <el-input v-model="versionForm.sourceUrl" maxlength="500" />
        </el-form-item>

        <el-form-item label="发行说明">
          <el-input
            v-model="versionForm.releaseNotes"
            type="textarea"
            :rows="4"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="versionDialogVisible = false">
          取消
        </el-button>

        <el-button
          type="primary"
          :loading="saving"
          @click="saveVersion"
        >
          保存版本
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.publisher-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.page-heading,
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

.page-heading h1 {
  margin: 0 0 8px;
  font-size: 24px;
}

.page-heading p,
.muted,
.metric-label {
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.7;
}

.page-heading p {
  margin: 0;
}

.section-card {
  margin-top: 16px;
}

.metric-label {
  margin-bottom: 8px;
}

.metric-value {
  font-size: 30px;
  font-weight: 700;
}

.entry-form {
  max-width: 760px;
  margin: 22px 0;
}

.insufficient-card {
  border-left: 3px solid var(--el-color-warning);
}

.reason-text {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.6;
}

.edit-alert {
  margin-top: 16px;
}

@media (max-width: 700px) {
  .page-heading,
  .card-header {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
