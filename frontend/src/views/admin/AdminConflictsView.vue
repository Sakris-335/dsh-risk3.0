<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ApiHttpError } from '../../api/http'
import {
  getConflictCandidates,
  getConflictDetail,
  getPendingReviewTasks,
  approveReviewTask,
  rejectReviewTask
} from '../../api/admin-pipeline'
import type {
  ConstraintConflict,
  ConstraintConflictStatus,
  ConstraintConflictSummary,
  PageResponse,
  ReviewTask
} from '../../types/api'

const route = useRoute()

const runId = ref<number | undefined>(
  route.query.runId ? Number(route.query.runId) : undefined
)
const runIdInput = ref<number | undefined>(runId.value)

const loading = ref(false)
const detailLoading = ref(false)
const actionLoading = ref(false)
const errorMessage = ref('')

const candidates = ref<ConstraintConflictSummary[]>([])
const page = ref(0)
const size = ref(10)
const total = ref(0)
const statusFilter = ref<ConstraintConflictStatus | ''>('')

const selectedCandidate = ref<ConstraintConflict | null>(null)
const detailVisible = ref(false)
const pendingReviewTask = ref<ReviewTask | null>(null)

const statusOptions = [
  { label: '全部状态', value: '' },
  { label: '待审核', value: 'PENDING' },
  { label: '已确认', value: 'VERIFIED' },
  { label: '已驳回', value: 'REJECTED' },
  { label: '已撤销', value: 'REVOKED' }
]

const evidenceText = computed(() => {
  const raw = selectedCandidate.value?.evidenceSnapshot
  if (!raw) return '后端未提供证据快照'

  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
})

function statusLabel(status: string) {
  const labels: Record<string, string> = {
    PENDING: '待审核',
    VERIFIED: '已确认',
    REJECTED: '已驳回',
    REVOKED: '已撤销'
  }
  return labels[status] || status
}

function statusType(status: string) {
  if (status === 'VERIFIED') return 'success'
  if (status === 'REJECTED' || status === 'REVOKED') return 'danger'
  return 'warning'
}

function formatTime(value?: string | null) {
  return value ? new Date(value).toLocaleString() : '—'
}

function validRunId(value?: number): value is number {
  return value !== undefined &&
    Number.isInteger(value) &&
    value > 0
}

async function loadCandidates() {
  if (!validRunId(runId.value)) {
    errorMessage.value = '请输入有效的分析任务 ID'
    candidates.value = []
    total.value = 0
    return
  }

  loading.value = true
  errorMessage.value = ''

  try {
    const result: PageResponse<ConstraintConflictSummary> =
      await getConflictCandidates(
        runId.value,
        page.value,
        size.value,
        statusFilter.value || undefined
      )

    candidates.value = result.content
    total.value = result.totalElements
  } catch (error) {
    errorMessage.value = error instanceof ApiHttpError
      ? error.message
      : '冲突候选加载失败'
  } finally {
    loading.value = false
  }
}

async function loadDetail(row: ConstraintConflictSummary) {
  if (!validRunId(runId.value)) return

  detailLoading.value = true
  detailVisible.value = true
  selectedCandidate.value = null
  pendingReviewTask.value = null

  try {
    selectedCandidate.value = await getConflictDetail(
      runId.value,
      row.id
    )

    if (selectedCandidate.value.status === 'PENDING') {
      const tasks = await getPendingReviewTasks()
      pendingReviewTask.value = tasks.find(
        task =>
          task.targetType === 'CONSTRAINT_CONFLICT' &&
          task.targetId === row.id &&
          task.status === 'PENDING'
      ) ?? null
    }
  } catch (error) {
    detailVisible.value = false
    ElMessage.error(
      error instanceof ApiHttpError
        ? error.message
        : '候选详情加载失败'
    )
  } finally {
    detailLoading.value = false
  }
}

async function reviewCandidate(decision: 'approve' | 'reject') {
  const task = pendingReviewTask.value
  if (!task || actionLoading.value) return

  let comment = ''

  try {
    const result = await ElMessageBox.prompt(
      decision === 'approve'
        ? '请填写审核意见（可留空）'
        : '请填写驳回原因（建议说明证据问题）',
      decision === 'approve' ? '确认候选' : '驳回候选',
      {
        inputType: 'textarea',
        inputPlaceholder: '审核意见',
        inputValidator: value =>
          value.length <= 2000 || '审核意见不能超过 2000 个字符',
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
    if (decision === 'approve') {
      await approveReviewTask(task.id, comment)
      ElMessage.success('候选审核已通过')
    } else {
      await rejectReviewTask(task.id, comment)
      ElMessage.success('候选已驳回')
    }

    if (selectedCandidate.value) {
      const latest = await getConflictDetail(
        selectedCandidate.value.analysisRunId,
        selectedCandidate.value.id
      )
      selectedCandidate.value = latest
    }

    pendingReviewTask.value = null
    await loadCandidates()
  } catch (error) {
    ElMessage.error(
      error instanceof ApiHttpError
        ? error.message
        : '审核操作失败'
    )
  } finally {
    actionLoading.value = false
  }
}

function onPageChange(value: number) {
  page.value = value - 1
  loadCandidates()
}

function applyRunId() {
  if (!validRunId(runIdInput.value)) {
    ElMessage.warning('分析任务 ID 必须是正整数')
    return
  }

  runId.value = runIdInput.value
  page.value = 0
  loadCandidates()
}

watch(
  () => route.query.runId,
  value => {
    const parsed = value ? Number(value) : undefined
    runId.value = parsed
    runIdInput.value = parsed
    page.value = 0
    if (validRunId(parsed)) loadCandidates()
  }
)

watch(statusFilter, () => {
  page.value = 0
  if (validRunId(runId.value)) loadCandidates()
})

onMounted(() => {
  if (validRunId(runId.value)) loadCandidates()
})
</script>

<template>
  <div class="page">
    <div class="heading">
      <div>
        <h2>冲突候选与 MUS 证据</h2>
        <p>查看全量分析发现的声明约束冲突候选及其代表性 MUS 成员。</p>
      </div>
      <el-button :loading="loading" @click="loadCandidates">
        刷新
      </el-button>
    </div>

    <el-card>
      <div class="filters">
        <div class="field">
          <label>分析任务 ID</label>
          <el-input-number
            v-model="runIdInput"
            :min="1"
            :step="1"
            :precision="0"
            controls-position="right"
          />
        </div>

        <el-button type="primary" @click="applyRunId">
          查询任务
        </el-button>

        <div class="field status-field">
          <label>候选状态</label>
          <el-select v-model="statusFilter" style="width: 150px">
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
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
        <div class="card-header">
          <strong>冲突候选列表</strong>
          <span class="muted">共 {{ total }} 项</span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="candidates"
        stripe
        row-key="id"
        empty-text="该分析任务暂无冲突候选"
      >
        <el-table-column prop="id" label="候选 ID" width="95" />
        <el-table-column prop="dependencyName" label="依赖模块" min-width="180" />
        <el-table-column prop="conflictType" label="冲突类型" min-width="160" />
        <el-table-column label="提取方式" min-width="160">
          <template #default="{ row }">
            <el-tag type="info" effect="plain">
              {{ row.extractionType === 'REPRESENTATIVE_MUS'
                ? '代表性 MUS'
                : row.extractionType }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="memberCount" label="MUS 成员数" width="110" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="165">
          <template #default="{ row }">
            {{ formatTime(row.createdAt) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="110">
          <template #default="{ row }">
            <el-button link type="primary" @click="loadDetail(row)">
              查看证据
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          background
          layout="total, prev, pager, next"
          :current-page="page + 1"
          :page-size="size"
          :total="total"
          @current-change="onPageChange"
        />
      </div>
    </el-card>

    <el-drawer
      v-model="detailVisible"
      title="冲突候选证据详情"
      size="680px"
    >
      <div v-loading="detailLoading">
        <template v-if="selectedCandidate">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="候选 ID">
              {{ selectedCandidate.id }}
            </el-descriptions-item>
            <el-descriptions-item label="分析任务 ID">
              {{ selectedCandidate.analysisRunId }}
            </el-descriptions-item>
            <el-descriptions-item label="依赖模块">
              {{ selectedCandidate.dependencyName }}
            </el-descriptions-item>
            <el-descriptions-item label="冲突类型">
              {{ selectedCandidate.conflictType }}
            </el-descriptions-item>
            <el-descriptions-item label="提取方式">
              {{ selectedCandidate.extractionType }}
            </el-descriptions-item>
            <el-descriptions-item label="成员数量">
              {{ selectedCandidate.memberCount }}
            </el-descriptions-item>
            <el-descriptions-item label="候选状态">
              <el-tag :type="statusType(selectedCandidate.status)">
                {{ statusLabel(selectedCandidate.status) }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">
              {{ formatTime(selectedCandidate.createdAt) }}
            </el-descriptions-item>
            <el-descriptions-item label="审核人 ID">
              {{ selectedCandidate.reviewedById ?? '—' }}
            </el-descriptions-item>
            <el-descriptions-item label="审核时间">
              {{ formatTime(selectedCandidate.reviewedAt) }}
            </el-descriptions-item>
          </el-descriptions>

          <h3>代表性 MUS 成员</h3>
          <el-alert
            type="info"
            :closable="false"
            show-icon
            title="成员说明"
          >
            下列成员是当前算法提取的一个代表性最小不可满足子集。
            每个成员展示插件版本及其对同一依赖模块的原始、规范化约束。
          </el-alert>

          <el-table
            :data="selectedCandidate.members"
            stripe
            row-key="id"
            class="member-table"
            empty-text="没有成员数据"
          >
            <el-table-column prop="pluginName" label="插件" min-width="150" />
            <el-table-column prop="pluginVersion" label="插件版本" width="110" />
            <el-table-column prop="dependencyName" label="依赖模块" min-width="130" />
            <el-table-column label="原始约束" min-width="180">
              <template #default="{ row }">
                <code>{{ row.rawConstraintSnapshot }}</code>
              </template>
            </el-table-column>
            <el-table-column label="规范化约束" min-width="180">
              <template #default="{ row }">
                <code>{{ row.normalizedSnapshot || '—' }}</code>
              </template>
            </el-table-column>
          </el-table>

          <h3>算法证据快照</h3>
          <pre class="evidence">{{ evidenceText }}</pre>

          <div v-if="selectedCandidate.status === 'PENDING'" class="review-area">
            <template v-if="pendingReviewTask">
              <el-alert
                type="warning"
                :closable="false"
                title="该候选存在待审核任务"
                :description="`审核任务 ID：${pendingReviewTask.id}`"
              />

              <div class="review-actions">
                <el-button
                  type="success"
                  :loading="actionLoading"
                  @click="reviewCandidate('approve')"
                >
                  审核通过
                </el-button>
                <el-button
                  type="danger"
                  plain
                  :loading="actionLoading"
                  @click="reviewCandidate('reject')"
                >
                  驳回候选
                </el-button>
              </div>
            </template>

            <el-alert
              v-else
              type="info"
              :closable="false"
              title="未找到对应的待审核任务"
              description="候选状态与审核任务可能存在状态差异，请刷新或检查审核中心。"
            />
          </div>

          <el-alert
            v-else
            type="info"
            :closable="false"
            class="review-area"
            title="该候选已不处于待审核状态"
          />
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.page { display: flex; flex-direction: column; gap: 18px; }
.heading, .card-header { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
h2 { margin: 0 0 8px; font-size: 22px; }
p, .muted { color: var(--el-text-color-secondary); }
.filters { display: flex; align-items: end; gap: 14px; flex-wrap: wrap; }
.field { display: flex; flex-direction: column; gap: 8px; }
.field label { font-size: 13px; color: var(--el-text-color-secondary); }
.status-field { margin-left: auto; }
.pagination { display: flex; justify-content: flex-end; margin-top: 18px; }
h3 { margin: 24px 0 12px; font-size: 16px; }
.member-table { margin-top: 14px; }
.evidence { max-height: 340px; overflow: auto; padding: 14px; border-radius: 8px; background: var(--el-fill-color-light); white-space: pre-wrap; overflow-wrap: anywhere; font-size: 12px; }
.review-area { margin-top: 20px; }
.review-actions { display: flex; gap: 12px; margin-top: 14px; }
</style>
