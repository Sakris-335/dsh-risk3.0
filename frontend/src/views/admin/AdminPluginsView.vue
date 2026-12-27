<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  getAdminPlugins,
  transferAdminPluginOwnership,
  updateAdminPluginStatus
} from '../../api/admin-plugins'
import { getAdminUsers } from '../../api/admin'
import { ApiHttpError } from '../../api/http'

import type {
  AdminPlugin,
  AdminPluginStatus,
  AdminUser,
  PageResponse
} from '../../types/api'

const router = useRouter()

const loading = ref(false)
const errorMessage = ref('')
const plugins = ref<AdminPlugin[]>([])

const page = ref(0)
const size = ref(10)
const totalElements = ref(0)
const totalPages = ref(0)

const statusFilter = ref<AdminPluginStatus | 'ALL'>('ALL')
const keyword = ref('')

const statusLoadingId = ref<number | null>(null)

// 归属转移弹窗状态。
const transferDialogVisible = ref(false)
const transferLoading = ref(false)
const transferSubmitting = ref(false)
const transferPlugin = ref<AdminPlugin | null>(null)
const transferPublisherId = ref<number | undefined>()
const availablePublishers = ref<AdminUser[]>([])

const statusOptions: Array<{
  label: string
  value: AdminPluginStatus | 'ALL'
}> = [
  { label: '全部状态', value: 'ALL' },
  { label: '草稿', value: 'DRAFT' },
  { label: '待审核', value: 'PENDING' },
  { label: '已发布', value: 'PUBLISHED' },
  { label: '已驳回', value: 'REJECTED' },
  { label: '已下架', value: 'DELISTED' },
  { label: '需要补充', value: 'INSUFFICIENT' }
]

function statusLabel(status: AdminPluginStatus): string {
  const labels: Record<AdminPluginStatus, string> = {
    DRAFT: '草稿',
    PENDING: '待审核',
    PUBLISHED: '已发布',
    REJECTED: '已驳回',
    DELISTED: '已下架',
    INSUFFICIENT: '需要补充'
  }

  return labels[status] ?? status
}

function statusTagType(
  status: AdminPluginStatus
): 'success' | 'warning' | 'danger' | 'info' {
  const types: Record<
    AdminPluginStatus,
    'success' | 'warning' | 'danger' | 'info'
  > = {
    DRAFT: 'info',
    PENDING: 'warning',
    PUBLISHED: 'success',
    REJECTED: 'danger',
    DELISTED: 'info',
    INSUFFICIENT: 'warning'
  }

  return types[status]
}

function formatTime(value?: string | null): string {
  if (!value) return '—'

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString()
}

function errorText(error: unknown, fallback: string): string {
  if (error instanceof ApiHttpError) {
    if (error.status === 401) {
      return '登录状态已失效，请重新登录。'
    }

    if (error.status === 403) {
      return '当前账号没有管理员权限。'
    }

    if (error.status === 404) {
      return error.message || '插件或目标账号不存在，可能已被删除。'
    }

    if (error.status === 409) {
      return error.message || '插件当前状态已变化，请刷新列表后重试。'
    }

    if (error.status === 400) {
      return error.message || '请求参数不合法，请检查输入。'
    }

    return error.message || fallback
  }

  return error instanceof Error
    ? error.message
    : fallback
}

function showError(error: unknown, fallback: string) {
  errorMessage.value = errorText(error, fallback)
  ElMessage.error(errorMessage.value)
}

function isCancel(error: unknown): boolean {
  return error === 'cancel' || error === 'close'
}

async function loadPlugins() {
  loading.value = true
  errorMessage.value = ''

  try {
    const result: PageResponse<AdminPlugin> = await getAdminPlugins({
      page: page.value,
      size: size.value,
      status: statusFilter.value === 'ALL'
        ? undefined
        : statusFilter.value,
      keyword: keyword.value.trim() || undefined
    })

    plugins.value = result.content
    totalElements.value = result.totalElements
    totalPages.value = result.totalPages

    // 当前页因状态变化或筛选而变空时，回退到最后一个有效页。
    if (
      plugins.value.length === 0 &&
      page.value > 0 &&
      page.value >= result.totalPages
    ) {
      page.value = Math.max(0, result.totalPages - 1)
      await loadPlugins()
    }
  } catch (error) {
    plugins.value = []
    totalElements.value = 0
    totalPages.value = 0
    showError(error, '管理员插件列表加载失败')
  } finally {
    loading.value = false
  }
}

async function applyFilters() {
  page.value = 0
  await loadPlugins()
}

async function resetFilters() {
  keyword.value = ''
  statusFilter.value = 'ALL'
  page.value = 0
  await loadPlugins()
}

async function handlePageChange(nextPage: number) {
  page.value = nextPage - 1
  await loadPlugins()
}

async function handleSizeChange(nextSize: number) {
  size.value = nextSize
  page.value = 0
  await loadPlugins()
}

async function togglePluginStatus(row: AdminPlugin) {
  if (statusLoadingId.value !== null) return

  if (
    row.status !== 'PUBLISHED' &&
    row.status !== 'DELISTED'
  ) {
    ElMessage.warning('只有已发布插件可以下架，已下架插件可以恢复。')
    return
  }

  const nextStatus =
    row.status === 'PUBLISHED' ? 'DELISTED' : 'PUBLISHED'

  const actionText =
    nextStatus === 'DELISTED' ? '下架' : '恢复上架'

  const description = nextStatus === 'DELISTED'
    ? `下架后，插件 ${row.name} 将不再出现在公开插件目录，也不能用于新的公开组合检查。历史检查记录不会被删除。`
    : `恢复上架后，插件 ${row.name} 将重新进入公开插件目录。`

  try {
    await ElMessageBox.confirm(
      description,
      `确认${actionText}`,
      {
        type: 'warning',
        confirmButtonText: `确认${actionText}`,
        cancelButtonText: '取消'
      }
    )
  } catch (error) {
    if (isCancel(error)) return
    showError(error, `${actionText}操作未能确认`)
    return
  }

  statusLoadingId.value = row.id

  try {
    await updateAdminPluginStatus(row.id, nextStatus)

    ElMessage.success(`插件${actionText}成功。`)
    await loadPlugins()
  } catch (error) {
    showError(
      error,
      `${actionText}失败，请刷新列表确认插件当前状态。`
    )

    // 409 表示服务端状态与页面状态不一致，刷新以同步真实状态。
    if (error instanceof ApiHttpError && error.status === 409) {
      await loadPlugins()
    }
  } finally {
    statusLoadingId.value = null
  }
}

async function openTransferDialog(row: AdminPlugin) {
  transferPlugin.value = row
  transferPublisherId.value = undefined
  availablePublishers.value = []
  transferDialogVisible.value = true
  transferLoading.value = true

  try {
    const users = await getAdminUsers()

    availablePublishers.value = users.filter(
      user => user.role === 'PUBLISHER' && user.status === 'ACTIVE'
    )
  } catch (error) {
    // 即使账号列表加载失败，也保留手动填写 ID 的入口。
    showError(error, '发布者账号列表加载失败，可手动输入发布者 ID。')
  } finally {
    transferLoading.value = false
  }
}

function selectPublisher(value: number | undefined) {
  transferPublisherId.value = value
}

async function submitOwnershipTransfer() {
  const plugin = transferPlugin.value
  const publisherId = transferPublisherId.value

  if (!plugin || transferSubmitting.value) return

  if (
    publisherId === undefined ||
    !Number.isInteger(publisherId) ||
    publisherId <= 0
  ) {
    ElMessage.warning('请输入有效的发布者 ID。')
    return
  }

  if (publisherId === plugin.publisherId) {
    ElMessage.info('该插件当前已经归属于所选发布者，无需重复转移。')
    return
  }

  const selectedPublisher = availablePublishers.value.find(
    user => user.id === publisherId
  )

  const targetLabel = selectedPublisher
    ? `${selectedPublisher.username}（ID：${selectedPublisher.id}）`
    : `发布者 ID ${publisherId}`

  try {
    await ElMessageBox.confirm(
      `确定将插件「${plugin.name}」的归属从「${plugin.publisherUsername || '未知发布者'}」转移到「${targetLabel}」吗？转移成功后，原发布者将不再拥有该插件的管理权限。`,
      '确认转移插件归属',
      {
        type: 'warning',
        confirmButtonText: '确认转移',
        cancelButtonText: '取消'
      }
    )
  } catch (error) {
    if (isCancel(error)) return
    showError(error, '归属转移操作未能确认')
    return
  }

  transferSubmitting.value = true

  try {
    await transferAdminPluginOwnership(
      plugin.id,
      publisherId
    )

    ElMessage.success('插件归属转移成功。')
    transferDialogVisible.value = false
    transferPlugin.value = null
    transferPublisherId.value = undefined

    await loadPlugins()
  } catch (error) {
    showError(
      error,
      '插件归属转移失败，请刷新后确认当前归属。'
    )

    if (error instanceof ApiHttpError && error.status === 409) {
      await loadPlugins()
    }
  } finally {
    transferSubmitting.value = false
  }
}

function goToAudit() {
  router.push('/admin/audit')
}

onMounted(loadPlugins)
</script>

<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <h1>管理员插件管理</h1>
        <p>
          查询全部状态的插件，执行下架、恢复上架和发布者归属转移。
          管理操作会由后端记录审计日志。
        </p>
      </div>

      <div class="heading-actions">
        <el-button @click="goToAudit">
          查看操作审计
        </el-button>

        <el-button
          type="primary"
          :loading="loading"
          @click="loadPlugins"
        >
          刷新列表
        </el-button>
      </div>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="状态操作说明"
      description="下架和恢复仅支持 PUBLISHED 与 DELISTED 之间切换。草稿、待审核、已驳回和需要补充状态不会显示状态操作按钮；服务端仍会进行最终状态校验。"
    />

    <el-card>
      <div class="filters">
        <div class="field">
          <label>插件状态</label>
          <el-select
            v-model="statusFilter"
            style="width: 170px"
            @change="applyFilters"
          >
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </div>

        <div class="field keyword-field">
          <label>关键词</label>
          <el-input
            v-model="keyword"
            clearable
            maxlength="150"
            placeholder="名称、作者前缀、包名或仓库地址"
            @keyup.enter="applyFilters"
          />
        </div>

        <div class="filter-actions">
          <el-button
            type="primary"
            :loading="loading"
            @click="applyFilters"
          >
            查询
          </el-button>

          <el-button
            :disabled="loading"
            @click="resetFilters"
          >
            重置
          </el-button>
        </div>
      </div>
    </el-card>

    <el-alert
      v-if="errorMessage"
      type="error"
      :title="errorMessage"
      :closable="false"
      show-icon
    />

    <el-card>
      <template #header>
        <div class="table-heading">
          <strong>插件列表</strong>
          <span class="muted">共 {{ totalElements }} 条</span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="plugins"
        stripe
        border
        row-key="id"
        empty-text="没有符合条件的插件"
      >
        <el-table-column
          prop="id"
          label="插件 ID"
          width="85"
          fixed="left"
        />

        <el-table-column
          prop="name"
          label="插件名称"
          min-width="160"
          show-overflow-tooltip
        />

        <el-table-column
          prop="authorPrefix"
          label="作者前缀"
          min-width="125"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.authorPrefix || '—' }}
          </template>
        </el-table-column>

        <el-table-column
          prop="packageName"
          label="包名"
          min-width="160"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.packageName || '—' }}
          </template>
        </el-table-column>

        <el-table-column
          label="发布者"
          min-width="150"
        >
          <template #default="{ row }">
            <div>{{ row.publisherDisplayName || row.publisherUsername || '—' }}</div>
            <span class="muted" v-if="row.publisherId">
              ID：{{ row.publisherId }}
            </span>
          </template>
        </el-table-column>

        <el-table-column
          label="仓库地址"
          min-width="190"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            <el-link
              v-if="row.repoUrl"
              :href="row.repoUrl"
              target="_blank"
              rel="noopener noreferrer"
              type="primary"
            >
              {{ row.repoUrl }}
            </el-link>
            <span v-else>—</span>
          </template>
        </el-table-column>

        <el-table-column
          label="状态"
          width="115"
        >
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column
          label="更新时间"
          min-width="175"
        >
          <template #default="{ row }">
            {{ formatTime(row.updatedAt) }}
          </template>
        </el-table-column>

        <el-table-column
          label="操作"
          fixed="right"
          width="230"
        >
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'PUBLISHED'"
              link
              type="danger"
              :loading="statusLoadingId === row.id"
              :disabled="statusLoadingId !== null && statusLoadingId !== row.id"
              @click="togglePluginStatus(row)"
            >
              下架
            </el-button>

            <el-button
              v-else-if="row.status === 'DELISTED'"
              link
              type="success"
              :loading="statusLoadingId === row.id"
              :disabled="statusLoadingId !== null && statusLoadingId !== row.id"
              @click="togglePluginStatus(row)"
            >
              恢复上架
            </el-button>

            <el-button
              link
              type="primary"
              :disabled="statusLoadingId !== null || transferSubmitting"
              @click="openTransferDialog(row)"
            >
              转移归属
            </el-button>

            <el-button
              link
              type="primary"
              @click="goToAudit"
            >
              审计
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          v-if="totalElements > 0"
          background
          layout="total, sizes, prev, pager, next"
          :current-page="page + 1"
          :page-size="size"
          :page-sizes="[10, 20, 50]"
          :total="totalElements"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>

    <el-dialog
      v-model="transferDialogVisible"
      title="转移插件归属"
      width="540px"
      destroy-on-close
    >
      <template v-if="transferPlugin">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="插件">
            {{ transferPlugin.name }}（ID：{{ transferPlugin.id }}）
          </el-descriptions-item>

          <el-descriptions-item label="当前发布者">
            {{ transferPlugin.publisherUsername || '未知' }}
            <span v-if="transferPlugin.publisherId">
              （ID：{{ transferPlugin.publisherId }}）
            </span>
          </el-descriptions-item>
        </el-descriptions>

        <el-form label-position="top" class="transfer-form">
          <el-form-item label="选择有效发布者">
            <el-select
              v-model="transferPublisherId"
              filterable
              clearable
              :loading="transferLoading"
              class="full-width"
              placeholder="选择 ACTIVE 状态的 PUBLISHER 账号"
            >
              <el-option
                v-for="user in availablePublishers"
                :key="user.id"
                :label="`${user.username}（ID：${user.id}）${user.displayName ? ` · ${user.displayName}` : ''}`"
                :value="user.id"
              />
            </el-select>
          </el-form-item>

          <div class="or-divider">或手动输入发布者 ID</div>

          <el-form-item label="目标发布者 ID">
            <el-input-number
              v-model="transferPublisherId"
              :min="1"
              :precision="0"
              :step="1"
              controls-position="right"
              class="full-width"
              placeholder="请输入正整数用户 ID"
            />
          </el-form-item>
        </el-form>

        <el-alert
          type="warning"
          show-icon
          :closable="false"
          title="归属转移不可由原发布者自行撤销"
          description="目标账号必须存在、角色为 PUBLISHER 且状态为 ACTIVE。手动输入的 ID 也会由后端执行校验。转移成功后，页面会自动刷新。"
        />
      </template>

      <template #footer>
        <el-button
          :disabled="transferSubmitting"
          @click="transferDialogVisible = false"
        >
          取消
        </el-button>

        <el-button
          type="primary"
          :loading="transferSubmitting"
          :disabled="transferLoading"
          @click="submitOwnershipTransfer"
        >
          确认转移
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.page-heading,
.table-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
}

.page-heading h1 {
  margin: 0;
  font-size: 24px;
}

.page-heading p {
  margin: 8px 0 0;
  color: var(--el-text-color-secondary);
  line-height: 1.6;
}

.heading-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.filters {
  display: flex;
  align-items: end;
  gap: 16px;
  flex-wrap: wrap;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.field label {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.keyword-field {
  flex: 1;
  min-width: 260px;
  max-width: 520px;
}

.filter-actions {
  display: flex;
  gap: 8px;
}

.muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}

.transfer-form {
  margin-top: 22px;
}

.full-width {
  width: 100%;
}

.or-divider {
  margin: 2px 0 14px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  text-align: center;
}

@media (max-width: 760px) {
  .page-heading {
    align-items: flex-start;
    flex-direction: column;
  }

  .heading-actions {
    width: 100%;
    flex-wrap: wrap;
  }

  .pagination {
    justify-content: flex-start;
    overflow-x: auto;
  }
}
</style>