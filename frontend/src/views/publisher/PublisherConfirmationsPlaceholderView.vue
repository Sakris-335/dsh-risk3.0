<template>
  <div class="confirmations-page">
    <el-card shadow="never" class="page-card">
      <div class="page-header">
        <div>
          <h1>宿主新版本重新确认</h1>
          <p class="page-description">
            查看新发布的 DSH 宿主版本产生的确认请求，
            并提交插件版本的兼容性响应。
          </p>
        </div>

        <el-button
          type="primary"
          :loading="loading"
          @click="loadRequests"
        >
          <el-icon><Refresh /></el-icon>
          刷新列表
        </el-button>
      </div>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        class="info-alert"
      >
        <template #title>
          响应说明
        </template>
        <div>
          选择“支持”或“不支持”后，系统会生成兼容性声明并提交审核；
          选择“暂不确认”不会生成声明，之后仍可重新响应。
        </div>
      </el-alert>

      <el-alert
        v-if="errorMessage"
        type="error"
        :closable="false"
        show-icon
        class="error-alert"
        :title="errorMessage"
      >
        <template #default>
          <el-button
            v-if="!permissionDenied"
            link
            type="primary"
            @click="loadRequests"
          >
            重新加载
          </el-button>
        </template>
      </el-alert>

      <div class="summary-row">
        <div class="summary-item">
          <span class="summary-label">请求总数</span>
          <strong>{{ requests.length }}</strong>
        </div>
        <div class="summary-item">
          <span class="summary-label">待响应</span>
          <strong>{{ pendingCount }}</strong>
        </div>
        <div class="summary-item">
          <span class="summary-label">暂不确认</span>
          <strong>{{ deferredCount }}</strong>
        </div>
        <div class="summary-item">
          <span class="summary-label">已响应</span>
          <strong>{{ respondedCount }}</strong>
        </div>
      </div>

      <el-table
        v-loading="loading"
        :data="requests"
        row-key="id"
        stripe
        empty-text="暂无宿主版本重新确认请求"
        class="request-table"
      >
        <el-table-column
          prop="pluginName"
          label="插件"
          min-width="150"
          show-overflow-tooltip
        />

        <el-table-column
          label="插件版本"
          min-width="115"
        >
          <template #default="{ row }">
            <span class="version-text">
              {{ row.pluginVersion }}
            </span>
          </template>
        </el-table-column>

        <el-table-column
          label="目标宿主版本"
          min-width="145"
        >
          <template #default="{ row }">
            <span class="version-text">
              {{ row.dshVersion }}
            </span>
          </template>
        </el-table-column>

        <el-table-column
          label="请求状态"
          min-width="115"
        >
          <template #default="{ row }">
            <el-tag
              :type="requestStatusType(row.status)"
              effect="light"
            >
              {{ requestStatusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column
          label="响应结论"
          min-width="115"
        >
          <template #default="{ row }">
            <el-tag
              v-if="row.responseStatus"
              :type="responseStatusType(row.responseStatus)"
              effect="light"
            >
              {{ responseStatusLabel(row.responseStatus) }}
            </el-tag>
            <span v-else class="muted-text">未明确响应</span>
          </template>
        </el-table-column>

        <el-table-column
          label="声明审核状态"
          min-width="140"
        >
          <template #default="{ row }">
            <el-tag
              v-if="row.compatibilityClaimId"
              :type="reviewStatusType(row.claimReviewStatus)"
              effect="light"
            >
              {{ reviewStatusLabel(row.claimReviewStatus) }}
            </el-tag>
            <span v-else class="muted-text">尚未生成声明</span>
          </template>
        </el-table-column>

        <el-table-column
          label="响应说明"
          min-width="180"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.responseNote || '—' }}
          </template>
        </el-table-column>

        <el-table-column
          label="证据链接"
          min-width="140"
        >
          <template #default="{ row }">
            <el-link
              v-if="row.evidenceUrl"
              :href="row.evidenceUrl"
              target="_blank"
              rel="noopener noreferrer"
              type="primary"
            >
              查看证据
            </el-link>
            <span v-else class="muted-text">—</span>
          </template>
        </el-table-column>

        <el-table-column
          label="创建时间"
          min-width="165"
        >
          <template #default="{ row }">
            {{ formatDate(row.createdAt) }}
          </template>
        </el-table-column>

        <el-table-column
          label="操作"
          fixed="right"
          width="150"
        >
          <template #default="{ row }">
            <el-button
              v-if="canRespond(row.status)"
              type="primary"
              link
              @click="openResponseDialog(row)"
            >
              {{ row.status === 'DEFERRED' ? '继续响应' : '提交响应' }}
            </el-button>

            <span v-else class="muted-text">
              已完成
            </span>
          </template>
        </el-table-column>
      </el-table>

      <el-empty
        v-if="!loading && !errorMessage && requests.length === 0"
        description="当前没有需要处理的宿主版本确认请求"
        :image-size="110"
      />
    </el-card>

    <el-dialog
      v-model="dialogVisible"
      title="提交宿主版本确认响应"
      width="560px"
      destroy-on-close
      :close-on-click-modal="!saving"
      :close-on-press-escape="!saving"
    >
      <template v-if="selectedRequest">
        <div class="dialog-context">
          <div>
            <span class="context-label">插件</span>
            <strong>{{ selectedRequest.pluginName }}</strong>
          </div>
          <div>
            <span class="context-label">插件版本</span>
            <strong>{{ selectedRequest.pluginVersion }}</strong>
          </div>
          <div>
            <span class="context-label">目标宿主版本</span>
            <strong>{{ selectedRequest.dshVersion }}</strong>
          </div>
        </div>

        <el-form
          label-position="top"
          class="response-form"
        >
          <el-form-item label="兼容性结论" required>
            <el-radio-group
              v-model="responseForm.decision"
              class="decision-group"
            >
              <el-radio value="SUPPORTED">
                支持
              </el-radio>
              <el-radio value="UNSUPPORTED">
                不支持
              </el-radio>
              <el-radio value="DEFER">
                暂不确认
              </el-radio>
            </el-radio-group>
          </el-form-item>

          <el-form-item label="响应说明">
            <el-input
              v-model="responseForm.responseNote"
              type="textarea"
              :rows="4"
              maxlength="1000"
              show-word-limit
              placeholder="可说明测试环境、验证结果、已知问题或暂不确认的原因"
            />
          </el-form-item>

          <el-form-item
            v-if="responseForm.decision !== 'DEFER'"
            label="证据链接"
          >
            <el-input
              v-model="responseForm.evidenceUrl"
              maxlength="500"
              show-word-limit
              placeholder="https://..."
            />
            <div class="field-tip">
              可填写 README、发行说明、测试报告或相关议题链接。
              仅接受 HTTP/HTTPS 地址。
            </div>
          </el-form-item>

          <el-alert
            v-if="responseForm.decision === 'SUPPORTED'"
            type="success"
            :closable="false"
            show-icon
          >
            提交后将创建“支持”兼容性声明，并进入审核流程。
          </el-alert>

          <el-alert
            v-else-if="responseForm.decision === 'UNSUPPORTED'"
            type="warning"
            :closable="false"
            show-icon
          >
            提交后将创建“不支持”兼容性声明，并进入审核流程。
          </el-alert>

          <el-alert
            v-else
            type="info"
            :closable="false"
            show-icon
          >
            暂不确认只更新请求状态，不创建兼容性声明；
            后续仍可重新提交明确响应。
          </el-alert>
        </el-form>
      </template>

      <template #footer>
        <el-button
          :disabled="saving"
          @click="dialogVisible = false"
        >
          取消
        </el-button>
        <el-button
          type="primary"
          :loading="saving"
          @click="submitResponse"
        >
          确认提交
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'

import { ApiHttpError } from '../../api/http'
import {
  getHostVersionConfirmations,
  respondToHostVersionConfirmation
} from '../../api/publisher'

import type {
  HostVersionConfirmation
} from '../../types/api'

import type {
  HostVersionConfirmationResponseRequest
} from '../../api/publisher'

type ConfirmationDecision =
  HostVersionConfirmationResponseRequest['decision']

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const saving = ref(false)
const errorMessage = ref('')
const permissionDenied = ref(false)

const requests = ref<HostVersionConfirmation[]>([])

const dialogVisible = ref(false)
const selectedRequest = ref<HostVersionConfirmation | null>(null)

const responseForm = reactive<HostVersionConfirmationResponseRequest>({
  decision: 'SUPPORTED',
  responseNote: '',
  evidenceUrl: ''
})

const pendingCount = computed(() =>
  requests.value.filter(item => item.status === 'PENDING').length
)

const deferredCount = computed(() =>
  requests.value.filter(item => item.status === 'DEFERRED').length
)

const respondedCount = computed(() =>
  requests.value.filter(item => item.status === 'RESPONDED').length
)

function getErrorMessage(error: unknown): string {
  if (error instanceof ApiHttpError) {
    return error.message
  }

  if (error instanceof Error) {
    return error.message
  }

  return '操作失败，请稍后重试'
}

function handleApiError(error: unknown, fallback: string) {
  if (error instanceof ApiHttpError) {
    if (error.status === 401) {
      ElMessage.warning('登录状态已失效，请重新登录')
      void router.push({
        name: 'Login',
        query: {
          redirect: route.fullPath
        }
      })
      return
    }

    if (error.status === 403) {
      permissionDenied.value = true
      errorMessage.value = '当前账号没有发布者权限，无法访问宿主重新确认功能。'
      return
    }

    if (error.status === 404) {
      errorMessage.value = '确认请求不存在或当前账号无权访问该请求，请刷新列表后重试。'
      return
    }

    if (error.status === 400 || error.status === 409) {
      errorMessage.value = error.message || fallback
      return
    }

    errorMessage.value = error.message || fallback
    return
  }

  errorMessage.value = getErrorMessage(error) || fallback
}

async function loadRequests() {
  loading.value = true
  errorMessage.value = ''
  permissionDenied.value = false

  try {
    requests.value = await getHostVersionConfirmations()
  } catch (error) {
    handleApiError(error, '加载宿主版本确认请求失败')
  } finally {
    loading.value = false
  }
}

function canRespond(status: string): boolean {
  return status === 'PENDING' || status === 'DEFERRED'
}

function openResponseDialog(row: HostVersionConfirmation) {
  if (!canRespond(row.status)) {
    return
  }

  selectedRequest.value = row

  responseForm.decision = 'SUPPORTED'
  responseForm.responseNote = row.responseNote || ''
  responseForm.evidenceUrl = ''

  dialogVisible.value = true
}

function validateResponseForm(): boolean {
  const note = responseForm.responseNote?.trim() || ''
  const evidenceUrl = responseForm.evidenceUrl?.trim() || ''

  if (note.length > 1000) {
    ElMessage.warning('响应说明不能超过1000个字符')
    return false
  }

  if (responseForm.decision !== 'DEFER' && evidenceUrl) {
    if (evidenceUrl.length > 500) {
      ElMessage.warning('证据地址不能超过500个字符')
      return false
    }

    try {
      const url = new URL(evidenceUrl)

      if (
        url.protocol !== 'http:' &&
        url.protocol !== 'https:'
      ) {
        ElMessage.warning('证据地址必须使用 HTTP 或 HTTPS')
        return false
      }
    } catch {
      ElMessage.warning('证据地址格式不正确')
      return false
    }
  }

  return true
}

async function submitResponse() {
  if (!selectedRequest.value || saving.value) {
    return
  }

  if (!validateResponseForm()) {
    return
  }

  const requestId = selectedRequest.value.id
  const decision = responseForm.decision as ConfirmationDecision

  const payload: HostVersionConfirmationResponseRequest = {
    decision,
    responseNote: responseForm.responseNote?.trim() || undefined,
    evidenceUrl:
      decision === 'DEFER'
        ? undefined
        : responseForm.evidenceUrl?.trim() || undefined
  }

  saving.value = true
  errorMessage.value = ''

  try {
    await respondToHostVersionConfirmation(requestId, payload)

    const successMessage =
      decision === 'DEFER'
        ? '已暂不确认，可在之后继续响应'
        : '响应已提交，兼容性声明已进入审核流程'

    ElMessage.success(successMessage)
    dialogVisible.value = false
    selectedRequest.value = null

    await loadRequests()
  } catch (error) {
    handleApiError(error, '提交确认响应失败')
  } finally {
    saving.value = false
  }
}

function requestStatusLabel(status: string): string {
  const labels: Record<string, string> = {
    PENDING: '待响应',
    DEFERRED: '暂不确认',
    RESPONDED: '已响应'
  }

  return labels[status] || status
}

function requestStatusType(
  status: string
): 'warning' | 'info' | 'success' | 'danger' {
  if (status === 'PENDING') return 'warning'
  if (status === 'DEFERRED') return 'info'
  if (status === 'RESPONDED') return 'success'
  return 'info'
}

function responseStatusLabel(status: string): string {
  const labels: Record<string, string> = {
    SUPPORTED: '支持',
    UNSUPPORTED: '不支持',
    UNKNOWN: '未知'
  }

  return labels[status] || status
}

function responseStatusType(
  status: string
): 'success' | 'danger' | 'info' | 'warning' {
  if (status === 'SUPPORTED') return 'success'
  if (status === 'UNSUPPORTED') return 'danger'
  return 'info'
}

function reviewStatusLabel(status?: string | null): string {
  if (!status) return '待审核'

  const labels: Record<string, string> = {
    PENDING: '待审核',
    VERIFIED: '审核通过',
    REJECTED: '审核未通过',
    INSUFFICIENT: '证据不足'
  }

  return labels[status] || status
}

function reviewStatusType(
  status?: string | null
): 'warning' | 'success' | 'danger' | 'info' {
  if (!status || status === 'PENDING') return 'warning'
  if (status === 'VERIFIED') return 'success'
  if (status === 'REJECTED') return 'danger'
  return 'info'
}

function formatDate(value?: string | null): string {
  if (!value) return '—'

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString()
}

onMounted(() => {
  loadRequests()
})
</script>

<style scoped>
.confirmations-page {
  width: 100%;
}

.page-card {
  min-height: 420px;
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 22px;
}

.page-header h1 {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 24px;
  font-weight: 600;
}

.page-description {
  margin: 10px 0 0;
  color: var(--el-text-color-secondary);
  line-height: 1.7;
}

.info-alert,
.error-alert {
  margin-bottom: 18px;
}

.summary-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin: 22px 0;
}

.summary-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-fill-color-blank);
}

.summary-label {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.summary-item strong {
  color: var(--el-text-color-primary);
  font-size: 23px;
  font-weight: 600;
}

.request-table {
  width: 100%;
}

.version-text {
  font-family: Consolas, Monaco, monospace;
}

.muted-text {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.dialog-context {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 22px;
  padding: 14px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}

.dialog-context > div {
  display: flex;
  flex-direction: column;
  gap: 7px;
  min-width: 0;
}

.context-label {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.dialog-context strong {
  overflow-wrap: anywhere;
  color: var(--el-text-color-primary);
  font-size: 14px;
}

.response-form {
  margin-top: 10px;
}

.decision-group {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
}

.field-tip {
  margin-top: 6px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.6;
}

@media (max-width: 768px) {
  .page-header {
    flex-direction: column;
  }

  .summary-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .dialog-context {
    grid-template-columns: 1fr;
  }
}
</style>
