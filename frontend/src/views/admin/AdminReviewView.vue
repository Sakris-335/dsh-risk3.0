<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import {
  approveAdminReviewTask,
  getAdminReviewTaskDetail,
  getAdminReviewTasks,
  rejectAdminReviewTask
} from '../../api/admin-review-audit'
import { ApiHttpError } from '../../api/http'

import type {
  ReviewTask,
  ReviewTargetType,
  ReviewTaskStatus
} from '../../types/api'

const loading = ref(false)
const detailLoading = ref(false)
const actionLoading = ref(false)

const tasks = ref<ReviewTask[]>([])
const selectedTask = ref<ReviewTask | null>(null)
const detailVisible = ref(false)

const typeFilter = ref<ReviewTargetType | 'ALL'>('ALL')
const submitterFilter = ref('')
const targetIdFilter = ref<number | undefined>()

const filteredTasks = computed(() => {
  const keyword = submitterFilter.value.trim().toLowerCase()

  return tasks.value.filter(task => {
    if (
      typeFilter.value !== 'ALL' &&
      task.targetType !== typeFilter.value
    ) {
      return false
    }

    if (
      keyword &&
      !task.submitterUsername.toLowerCase().includes(keyword)
    ) {
      return false
    }

    if (
      targetIdFilter.value !== undefined &&
      task.targetId !== targetIdFilter.value
    ) {
      return false
    }

    return true
  })
})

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
    tasks.value = await getAdminReviewTasks()
  } catch (error) {
    tasks.value = []
    showError(error, '待审核任务加载失败')
  } finally {
    loading.value = false
  }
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

async function handleReview(decision: 'approve' | 'reject') {
  const task = selectedTask.value

  if (!task || task.status !== 'PENDING' || actionLoading.value) {
    return
  }

  let comment = ''

  try {
    const result = await ElMessageBox.prompt(
      decision === 'approve'
        ? '可填写本次审核意见，也可以留空。'
        : '请填写驳回原因。',
      decision === 'approve' ? '审核通过' : '驳回任务',
      {
        inputType: 'textarea',
        inputPlaceholder: '审核意见',
        inputValidator: value => {
          if (value.length > 2000) {
            return '审核意见不能超过 2000 个字符'
          }

          if (decision === 'reject' && !value.trim()) {
            return '请填写驳回原因'
          }

          return true
        },
        confirmButtonText: decision === 'approve' ? '确认通过' : '确认驳回',
        cancelButtonText: '取消'
      }
    )

    comment = result.value || ''
  } catch {
    return
  }

  actionLoading.value = true

  try {
    const updated = decision === 'approve'
      ? await approveAdminReviewTask(task.id, comment)
      : await rejectAdminReviewTask(task.id, comment)

    selectedTask.value = updated

    ElMessage.success(
      decision === 'approve' ? '审核已通过' : '审核任务已驳回'
    )

    await loadTasks()
  } catch (error) {
    showError(error, '审核操作失败，请刷新后确认任务状态')
  } finally {
    actionLoading.value = false
  }
}

function resetFilters() {
  typeFilter.value = 'ALL'
  submitterFilter.value = ''
  targetIdFilter.value = undefined
}

onMounted(loadTasks)
</script>

<template>
  <div class="page">
    <div class="heading">
      <div>
        <h2>审核中心</h2>
        <p>处理插件、兼容性声明、人工关系和冲突候选的待审核任务。</p>
      </div>

      <el-button :loading="loading" @click="loadTasks">
        刷新任务
      </el-button>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="当前审核列表仅展示待审核任务"
      description="后端目前没有审核历史分页查询接口。任务通过或驳回后会从待审核列表移除，处理结果可在操作审计页面查询。"
    />

    <el-card>
      <div class="filters">
        <div class="field">
          <label>目标类型</label>
          <el-select v-model="typeFilter" style="width: 180px">
            <el-option label="全部类型" value="ALL" />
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
            style="width: 190px"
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
          />
        </div>

        <el-button @click="resetFilters">重置</el-button>
      </div>
    </el-card>

    <el-card>
      <template #header>
        <div class="card-header">
          <strong>待审核任务</strong>
          <span class="muted">
            当前待审核 {{ tasks.length }} 项，筛选后 {{ filteredTasks.length }} 项
          </span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="filteredTasks"
        stripe
        row-key="id"
        empty-text="当前没有符合条件的待审核任务"
      >
        <el-table-column prop="id" label="任务 ID" width="95" />

        <el-table-column label="目标类型" min-width="130">
          <template #default="{ row }">
            {{ targetTypeLabel(row.targetType) }}
          </template>
        </el-table-column>

        <el-table-column prop="targetId" label="目标 ID" width="100" />

        <el-table-column
          prop="submitterUsername"
          label="提交人"
          min-width="130"
        />

        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="提交时间" min-width="180">
          <template #default="{ row }">
            {{ formatTime(row.createdAt) }}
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

            <el-descriptions-item label="审核意见">
              {{ selectedTask.comment || '暂无审核意见' }}
            </el-descriptions-item>
          </el-descriptions>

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
          </div>

          <el-alert
            v-else
            class="review-actions"
            type="info"
            :closable="false"
            title="该任务已经处理，不能重复审核。"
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

.review-actions {
  display: flex;
  gap: 12px;
  margin-top: 22px;
}
</style>