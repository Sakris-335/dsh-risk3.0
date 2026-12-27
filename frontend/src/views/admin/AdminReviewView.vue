<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  approveAdminReviewTask,
  getAdminReviewHistory,
  getAdminReviewTaskDetail,
  markAdminReviewInsufficient,
  rejectAdminReviewTask,
  revokeAdminRelation
} from '../../api/admin-review-audit'
import { ApiHttpError } from '../../api/http'

import type {
  PageResponse,
  ReviewTask,
  ReviewTargetType,
  ReviewTaskStatus
} from '../../types/api'

const loading = ref(false)
const detailLoading = ref(false)
const actionLoading = ref(false)

const page = ref(0)
const size = ref(10)
const totalElements = ref(0)
const totalPages = ref(0)
const tasks = ref<ReviewTask[]>([])

const selectedTask = ref<ReviewTask | null>(null)
const detailVisible = ref(false)
const revokedRelationIds = ref<Set<number>>(new Set())

const statusFilter = ref<ReviewTaskStatus | 'ALL'>('ALL')
const typeFilter = ref<ReviewTargetType | 'ALL'>('ALL')
const submitterFilter = ref('')
const targetIdFilter = ref<number | undefined>()

const statusOptions: Array<{
  label: string
  value: ReviewTaskStatus | 'ALL'
}> = [
  { label: '全部状态', value: 'ALL' },
  { label: '待审核', value: 'PENDING' },
  { label: '已通过', value: 'APPROVED' },
  { label: '已驳回', value: 'REJECTED' },
  { label: '需要补充', value: 'INSUFFICIENT' }
]

const targetTypeOptions: Array<{
  label: string
  value: ReviewTargetType
}> = [
  { label: '插件', value: 'PLUGIN' },
  { label: '兼容性声明', value: 'CLAIM' },
  { label: '人工关系', value: 'MANUAL_RELATION' },
  { label: '冲突候选', value: 'CONSTRAINT_CONFLICT' }
]

function targetTypeLabel(value: ReviewTargetType): string {
  const labels: Record<ReviewTargetType, string> = {
    PLUGIN: '插件',
    CLAIM: '兼容性声明',
    MANUAL_RELATION: '人工关系',
    CONSTRAINT_CONFLICT: '冲突候选'
  }

  return labels[value] ?? value
}

function statusLabel(status: ReviewTaskStatus): string {
  const labels: Record<ReviewTaskStatus, string> = {
    PENDING: '待审核',
    APPROVED: '已通过',
    REJECTED: '已驳回',
    INSUFFICIENT: '需要补充'
  }

  return labels[status] ?? status
}

function statusType(
  status: ReviewTaskStatus
): 'warning' | 'success' | 'danger' | 'info' {
  const types: Record<
    ReviewTaskStatus,
    'warning' | 'success' | 'danger' | 'info'
  > = {
    PENDING: 'warning',
    APPROVED: 'success',
    REJECTED: 'danger',
    INSUFFICIENT: 'info'
  }

  return types[status]
}

function formatTime(value: string | null | undefined): string {
  if (!value) return '—'

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value

  return date.toLocaleString()
}

function showError(error: unknown, fallback: string) {
  ElMessage.error(
    error instanceof ApiHttpError ? error.message : fallback
  )
}

async function loadTasks() {
  loading.value = true

  try {
    const result: PageResponse<ReviewTask> = await getAdminReviewHistory({
      page: page.value,
      size: size.value,
      status: statusFilter.value === 'ALL'
        ? undefined
        : statusFilter.value,
      targetType: typeFilter.value === 'ALL'
        ? undefined
        : typeFilter.value,
      submitter: submitterFilter.value.trim() || undefined,
      targetId: targetIdFilter.value
    })

    tasks.value = result.content
    totalElements.value = result.totalElements
    totalPages.value = result.totalPages

    // 当前页因筛选或任务状态变化而变空时，回到上一页。
    if (
      tasks.value.length === 0 &&
      page.value > 0 &&
      page.value >= result.totalPages
    ) {
      page.value = Math.max(0, result.totalPages - 1)
      await loadTasks()
    }
  } catch (error) {
    tasks.value = []
    totalElements.value = 0
    totalPages.value = 0
    showError(error, '审核历史加载失败')
  } finally {
    loading.value = false
  }
}

async function applyFilters() {
  page.value = 0
  await loadTasks()
}

async function resetFilters() {
  statusFilter.value = 'ALL'
  typeFilter.value = 'ALL'
  submitterFilter.value = ''
  targetIdFilter.value = undefined
  page.value = 0
  await loadTasks()
}

async function handlePageChange(nextPage: number) {
  page.value = nextPage - 1
  await loadTasks()
}

async function handleSizeChange(nextSize: number) {
  size.value = nextSize
  page.value = 0
  await loadTasks()
}

async function openDetail(row: ReviewTask) {
  detailLoading.value = true
  detailVisible.value = true
  selectedTask.value = row

  try {
    selectedTask.value = await getAdminReviewTaskDetail(row.id)
  } catch (error) {
    detailVisible.value = false
    showError(error, '审核任务详情加载失败')
  } finally {
    detailLoading.value = false
  }
}

async function promptComment(
  action: 'approve' | 'reject' | 'insufficient'
): Promise<string | null> {
  const config = {
    approve: {
      title: '审核通过',
      message: '可填写本次审核意见，也可以留空。',
      placeholder: '审核意见（选填）',
      confirm: '确认通过',
      required: false
    },
    reject: {
      title: '驳回任务',
      message: '请填写驳回原因。',
      placeholder: '驳回原因（必填）',
      confirm: '确认驳回',
      required: true
    },
    insufficient: {
      title: '标记材料不足',
      message: '请明确告知发布者需要补充或修正的材料。',
      placeholder: '不足原因（必填）',
      confirm: '确认标记不足',
      required: true
    }
  }[action]

  try {
    const result = await ElMessageBox.prompt(
      config.message,
      config.title,
      {
        inputType: 'textarea',
        inputPlaceholder: config.placeholder,
        inputValidator: value => {
          if (config.required && !value.trim()) {
            return '请填写原因'
          }

          if (value.length > 2000) {
            return '审核意见不能超过 2000 个字符'
          }

          return true
        },
        confirmButtonText: config.confirm,
        cancelButtonText: '取消',
        inputValue: ''
      }
    )

    return result.value.trim()
  } catch {
    return null
  }
}

async function handleReview(
  decision: 'approve' | 'reject' | 'insufficient'
) {
  const task = selectedTask.value

  if (!task || task.status !== 'PENDING' || actionLoading.value) {
    return
  }

  const comment = await promptComment(decision)
  if (comment === null) return

  if (decision === 'insufficient' && !comment) {
    ElMessage.warning('标记材料不足必须填写原因')
    return
  }

  actionLoading.value = true

  try {
    let updated: ReviewTask

    if (decision === 'approve') {
      updated = await approveAdminReviewTask(task.id, comment)
    } else if (decision === 'reject') {
      updated = await rejectAdminReviewTask(task.id, comment)
    } else {
      updated = await markAdminReviewInsufficient(task.id, comment)
    }

    selectedTask.value = updated

    const successMessage = {
      approve: '审核已通过',
      reject: '审核任务已驳回',
      insufficient: '已标记材料不足，发布者可按意见修正后重新提交'
    }[decision]

    ElMessage.success(successMessage)
    await loadTasks()
  } catch (error) {
    showError(error, '审核操作失败，请刷新后确认任务状态')
  } finally {
    actionLoading.value = false
  }
}

async function handleRevokeRelation(task: ReviewTask) {
  if (
    task.targetType !== 'MANUAL_RELATION'
    || task.status !== 'APPROVED'
    || actionLoading.value
    || revokedRelationIds.value.has(task.targetId)
  ) {
    return
  }

  try {
    await ElMessageBox.confirm(
      `确认撤销人工关系 #${task.targetId}？撤销后该关系不再参与新组合检查，历史报告不受影响。`,
      '撤销人工关系',
      {
        type: 'warning',
        confirmButtonText: '确认撤销',
        cancelButtonText: '取消'
      }
    )
  } catch {
    return
  }

  actionLoading.value = true

  try {
    await revokeAdminRelation(task.targetId)

    revokedRelationIds.value = new Set([
      ...revokedRelationIds.value,
      task.targetId
    ])

    ElMessage.success(
      `人工关系 #${task.targetId} 已撤销；如果此前已撤销，本次操作为幂等成功`
    )

    await loadTasks()
  } catch (error) {
    showError(error, '人工关系撤销失败，请刷新后确认关系状态')
  } finally {
    actionLoading.value = false
  }
}

onMounted(loadTasks)
</script>

<template>
  <div class="page">
    <div class="heading">
      <div>
        <h2>审核中心</h2>
        <p>统一查看审核任务历史，处理待审核任务并追踪补充材料闭环。</p>
      </div>

      <el-button :loading="loading" @click="loadTasks">
        刷新
      </el-button>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="审核历史包含全部状态"
      description="标记材料不足后，任务及对应业务记录会进入 INSUFFICIENT 状态。发布者修正材料并重新提交后，会生成新的待审核任务，原任务保留在历史中。"
    />

    <el-card>
      <div class="filters">
        <div class="field">
          <label>任务状态</label>
          <el-select
            v-model="statusFilter"
            style="width: 150px"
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

        <div class="field">
          <label>目标类型</label>
          <el-select
            v-model="typeFilter"
            clearable
            style="width: 170px"
            placeholder="全部类型"
          >
            <el-option
              v-for="item in targetTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </div>

        <div class="field">
          <label>提交人</label>
          <el-input
            v-model="submitterFilter"
            clearable
            placeholder="按用户名筛选"
            style="width: 180px"
            @keyup.enter="applyFilters"
          />
        </div>

        <div class="field">
          <label>目标 ID</label>
          <el-input-number
            v-model="targetIdFilter"
            :min="1"
            :precision="0"
            :step="1"
            controls-position="right"
            placeholder="目标 ID"
            clearable
          />
        </div>

        <el-button type="primary" @click="applyFilters">
          查询
        </el-button>
        <el-button @click="resetFilters">
          重置
        </el-button>
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <strong>审核任务历史</strong>
          <span class="muted">
            共 {{ totalElements }} 条记录
          </span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="tasks"
        stripe
        row-key="id"
        empty-text="没有符合条件的审核任务"
      >
        <el-table-column prop="id" label="任务 ID" width="90" />

        <el-table-column label="目标类型" min-width="130">
          <template #default="{ row }">
            {{ targetTypeLabel(row.targetType) }}
          </template>
        </el-table-column>

        <el-table-column prop="targetId" label="目标 ID" width="100" />

        <el-table-column
          prop="submitterUsername"
          label="提交人"
          min-width="120"
        />

        <el-table-column label="状态" width="115">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="提交时间" min-width="175">
          <template #default="{ row }">
            {{ formatTime(row.createdAt) }}
          </template>
        </el-table-column>

        <el-table-column label="审核时间" min-width="175">
          <template #default="{ row }">
            {{ formatTime(row.reviewedAt) }}
          </template>
        </el-table-column>

        <el-table-column label="审核意见" min-width="200">
          <template #default="{ row }">
            <span class="comment-cell">
              {{ row.comment || '—' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="操作" fixed="right" width="110">
          <template #default="{ row }">
            <el-button
              link
              type="primary"
              @click="openDetail(row)"
            >
              查看详情
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          :current-page="page + 1"
          :page-size="size"
          :page-sizes="[10, 20, 50]"
          :total="totalElements"
          :disabled="loading"
          background
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>

    <el-drawer
      v-model="detailVisible"
      title="审核任务详情"
      size="560px"
    >
      <div v-loading="detailLoading">
        <template v-if="selectedTask">
          <el-descriptions :column="1" border>
            <el-descriptions-item label="任务 ID">
              {{ selectedTask.id }}
            </el-descriptions-item>

            <el-descriptions-item label="目标类型">
              {{ targetTypeLabel(selectedTask.targetType) }}
            </el-descriptions-item>

            <el-descriptions-item label="目标 ID">
              {{ selectedTask.targetId }}
            </el-descriptions-item>

            <el-descriptions-item label="提交人">
              {{ selectedTask.submitterUsername }}
              (ID: {{ selectedTask.submitterId }})
            </el-descriptions-item>

            <el-descriptions-item label="任务状态">
              <el-tag :type="statusType(selectedTask.status)">
                {{ statusLabel(selectedTask.status) }}
              </el-tag>
            </el-descriptions-item>

            <el-descriptions-item label="提交时间">
              {{ formatTime(selectedTask.createdAt) }}
            </el-descriptions-item>

            <el-descriptions-item label="审核人">
              {{ selectedTask.reviewerUsername || '—' }}
              <span v-if="selectedTask.reviewerId">
                (ID: {{ selectedTask.reviewerId }})
              </span>
            </el-descriptions-item>

            <el-descriptions-item label="审核时间">
              {{ formatTime(selectedTask.reviewedAt) }}
            </el-descriptions-item>
          </el-descriptions>

          <section class="comment-panel">
            <h3>审核意见 / 补充要求</h3>
            <el-alert
              v-if="selectedTask.comment"
              :type="selectedTask.status === 'INSUFFICIENT' ? 'warning' : 'info'"
              :closable="false"
              show-icon
              :title="selectedTask.comment"
            />
            <el-empty
              v-else
              :image-size="60"
              description="暂无审核意见"
            />
          </section>

          <div
            v-if="selectedTask.status === 'PENDING'"
            class="review-actions"
          >
            <el-button
              type="success"
              :loading="actionLoading"
              @click="handleReview('approve')"
            >
              审核通过
            </el-button>

            <el-button
              type="danger"
              plain
              :loading="actionLoading"
              @click="handleReview('reject')"
            >
              驳回任务
            </el-button>

            <el-button
              type="warning"
              plain
              :loading="actionLoading"
              @click="handleReview('insufficient')"
            >
              标记材料不足
            </el-button>
          </div>

          <div
            v-else-if="
              selectedTask.targetType === 'MANUAL_RELATION'
              && selectedTask.status === 'APPROVED'
            "
            class="review-actions"
          >
            <el-button
              type="danger"
              plain
              :loading="actionLoading"
              :disabled="revokedRelationIds.has(selectedTask.targetId)"
              @click="handleRevokeRelation(selectedTask)"
            >
              {{
                revokedRelationIds.has(selectedTask.targetId)
                  ? '本次会话已撤销'
                  : '撤销人工关系'
              }}
            </el-button>

            <el-alert
              type="info"
              :closable="false"
              title="撤销只影响新组合检查，历史检查报告保留原快照。"
            />
          </div>

          <el-alert
            v-else
            class="review-actions"
            type="info"
            :closable="false"
            :title="`该任务已处理：${statusLabel(selectedTask.status)}。历史任务不可重复审核。`"
          />
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.heading,
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

h2 {
  margin: 0 0 8px;
  font-size: 22px;
}

p,
.muted {
  color: var(--el-text-color-secondary);
}

.filters {
  display: flex;
  align-items: end;
  gap: 14px;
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

.comment-cell {
  display: inline-block;
  max-width: 320px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  vertical-align: bottom;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 20px;
}

.comment-panel {
  margin-top: 22px;
}

.comment-panel h3 {
  margin: 0 0 12px;
  font-size: 15px;
}

.review-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 22px;
}

@media (max-width: 700px) {
  .heading,
  .card-header {
    align-items: flex-start;
    flex-direction: column;
  }

  .pagination {
    justify-content: flex-start;
    overflow-x: auto;
  }
}
</style>
