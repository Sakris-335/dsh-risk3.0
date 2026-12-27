<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ApiHttpError } from '../../api/http'
import {
  getAnalysisRuns,
  getAnalysisRun,
  startAnalysisRun
} from '../../api/admin-pipeline'
import type { AnalysisRun, PageResponse } from '../../types/api'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const starting = ref(false)
const runs = ref<AnalysisRun[]>([])
const page = ref(0)
const size = ref(10)
const total = ref(0)
const selectedRun = ref<AnalysisRun | null>(null)
const detailVisible = ref(false)

function openRunDetail(row: AnalysisRun) {
  selectedRun.value = row
  detailVisible.value = true
}

const batchId = ref<number | undefined>(
  route.query.batchId ? Number(route.query.batchId) : undefined
)
const errorMessage = ref('')

const canUseBatch = computed(() =>
  batchId.value !== undefined &&
  Number.isInteger(batchId.value) &&
  batchId.value > 0
)

function statusLabel(status: string) {
  const labels: Record<string, string> = {
    PENDING: '等待执行',
    RUNNING: '执行中',
    COMPLETED: '已完成',
    PARTIAL: '部分完成',
    FAILED: '失败'
  }
  return labels[status] || status
}

function statusType(status: string) {
  if (status === 'COMPLETED') return 'success'
  if (status === 'PARTIAL') return 'warning'
  if (status === 'FAILED') return 'danger'
  if (status === 'RUNNING') return 'primary'
  return 'info'
}

function formatTime(value?: string | null) {
  return value ? new Date(value).toLocaleString() : '—'
}

function formatDuration(value?: number | null) {
  if (value === null || value === undefined) return '—'
  return value < 1000
    ? `${value} ms`
    : `${(value / 1000).toFixed(2)} s`
}

async function loadRuns() {
  loading.value = true
  errorMessage.value = ''

  try {
    const result: PageResponse<AnalysisRun> =
      await getAnalysisRuns(page.value, size.value)

    runs.value = result.content
    total.value = result.totalElements

    if (selectedRun.value) {
      const latest = runs.value.find(
        item => item.id === selectedRun.value?.id
      )
      if (latest) selectedRun.value = latest
    }
  } catch (error) {
    errorMessage.value = error instanceof ApiHttpError
      ? error.message
      : '分析任务列表加载失败'
  } finally {
    loading.value = false
  }
}

async function startRun() {
  if (starting.value) return

  if (batchId.value !== undefined && !canUseBatch.value) {
    ElMessage.warning('导入批次 ID 必须为正整数')
    return
  }

  try {
    await ElMessageBox.confirm(
      canUseBatch.value
        ? `将对导入批次 ${batchId.value} 启动分析，是否继续？`
        : '将对当前正式准入数据启动全量分析，是否继续？',
      '启动分析任务',
      { type: 'warning', confirmButtonText: '启动', cancelButtonText: '取消' }
    )
  } catch {
    return
  }

  starting.value = true
  try {
    const created = await startAnalysisRun(
      canUseBatch.value
        ? { importBatchId: batchId.value }
        : {}
    )

    ElMessage.success(`分析任务 #${created.id} 已创建`)
    page.value = 0
    await loadRuns()
    selectedRun.value = created
  } catch (error) {
    ElMessage.error(
      error instanceof ApiHttpError
        ? error.message
        : '启动分析任务失败'
    )
  } finally {
    starting.value = false
  }
}

async function refreshRun(row: AnalysisRun) {
  try {
    const latest = await getAnalysisRun(row.id)
    const index = runs.value.findIndex(item => item.id === row.id)
    if (index >= 0) runs.value[index] = latest
    if (selectedRun.value?.id === row.id) selectedRun.value = latest
    ElMessage.success('任务状态已刷新')
  } catch (error) {
    ElMessage.error(
      error instanceof ApiHttpError ? error.message : '刷新任务失败'
    )
  }
}

function openConflicts(row: AnalysisRun) {
  router.push({
    path: '/admin/conflicts',
    query: { runId: String(row.id) }
  })
}

function onPageChange(value: number) {
  page.value = value - 1
  loadRuns()
}

watch(
  () => route.query.batchId,
  value => {
    batchId.value = value ? Number(value) : undefined
  }
)

onMounted(loadRuns)
</script>

<template>
  <div class="page">
    <div class="heading">
      <div>
        <h2>全量分析任务</h2>
        <p>启动并跟踪正式准入数据或指定导入批次的约束分析。</p>
      </div>
      <el-button :loading="loading" @click="loadRuns">
        刷新列表
      </el-button>
    </div>

    <el-card>
      <template #header><strong>启动分析</strong></template>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="分析范围说明"
      >
        不填写批次 ID：分析当前正式准入数据。
        填写批次 ID：仅分析该批次中成功导入且满足正式准入条件的数据。
        指定批次必须为 COMPLETED 或 PARTIAL。
      </el-alert>

      <div class="start-form">
        <div class="field">
          <label>导入批次 ID（可选）</label>
          <el-input-number
            v-model="batchId"
            :min="1"
            :step="1"
            :precision="0"
            controls-position="right"
            placeholder="留空表示当前正式数据"
          />
        </div>

        <el-button
          type="primary"
          :loading="starting"
          @click="startRun"
        >
          启动全量分析
        </el-button>

        <el-button
          v-if="batchId !== undefined"
          @click="batchId = undefined"
        >
          清除批次范围
        </el-button>
      </div>

      <div v-if="batchId !== undefined && !canUseBatch" class="hint error">
        批次 ID 必须是大于 0 的整数。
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
          <strong>分析任务列表</strong>
          <span class="muted">共 {{ total }} 项</span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="runs"
        stripe
        row-key="id"
        empty-text="暂无分析任务"
      >
        <el-table-column prop="id" label="任务 ID" width="90" />
        <el-table-column prop="datasetVersion" label="数据集版本" min-width="180" />
        <el-table-column label="来源批次" width="110">
          <template #default="{ row }">
            {{ row.importBatchId ?? '正式数据' }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="pluginCount" label="插件数" width="85" />
        <el-table-column prop="dependencyCount" label="依赖数" width="85" />
        <el-table-column prop="unknownDependencyCount" label="未知依赖" width="100" />
        <el-table-column prop="groupCount" label="依赖组" width="85" />
        <el-table-column prop="candidateCount" label="候选数" width="85" />
        <el-table-column label="耗时" width="100">
          <template #default="{ row }">
            {{ formatDuration(row.durationMs) }}
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="165">
          <template #default="{ row }">
            {{ formatTime(row.createdAt) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="190">
          <template #default="{ row }">
            <el-button link type="primary" @click="openRunDetail(row)">
              详情
            </el-button>
            <el-button link @click="refreshRun(row)">
              刷新状态
            </el-button>
            <el-button
              link
              type="primary"
              :disabled="row.candidateCount === 0"
              @click="openConflicts(row)"
            >
              候选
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
      title="分析任务详情"
      size="520px"
    >
      <template v-if="selectedRun">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="任务 ID">
            {{ selectedRun.id }}
          </el-descriptions-item>
          <el-descriptions-item label="数据集版本">
            {{ selectedRun.datasetVersion }}
          </el-descriptions-item>
          <el-descriptions-item label="导入批次">
            {{ selectedRun.importBatchId ?? '当前正式准入数据' }}
          </el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusType(selectedRun.status)">
              {{ statusLabel(selectedRun.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="解析器版本">
            {{ selectedRun.parserVersion }}
          </el-descriptions-item>
          <el-descriptions-item label="算法版本">
            {{ selectedRun.algorithmVersion }}
          </el-descriptions-item>
          <el-descriptions-item label="插件数">
            {{ selectedRun.pluginCount }}
          </el-descriptions-item>
          <el-descriptions-item label="依赖数">
            {{ selectedRun.dependencyCount }}
          </el-descriptions-item>
          <el-descriptions-item label="未知依赖数">
            {{ selectedRun.unknownDependencyCount }}
          </el-descriptions-item>
          <el-descriptions-item label="依赖组数">
            {{ selectedRun.groupCount }}
          </el-descriptions-item>
          <el-descriptions-item label="冲突候选数">
            {{ selectedRun.candidateCount }}
          </el-descriptions-item>
          <el-descriptions-item label="耗时">
            {{ formatDuration(selectedRun.durationMs) }}
          </el-descriptions-item>
          <el-descriptions-item label="错误摘要">
            {{ selectedRun.errorSummary || '—' }}
          </el-descriptions-item>
        </el-descriptions>

        <el-button
          class="drawer-action"
          type="primary"
          :disabled="selectedRun.candidateCount === 0"
          @click="openConflicts(selectedRun)"
        >
          查看冲突候选与 MUS 证据
        </el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.page { display: flex; flex-direction: column; gap: 18px; }
.heading, .card-header { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
h2 { margin: 0 0 8px; font-size: 22px; }
p, .muted { color: var(--el-text-color-secondary); }
.start-form { display: flex; align-items: end; gap: 14px; flex-wrap: wrap; margin-top: 18px; }
.field { display: flex; flex-direction: column; gap: 8px; }
.field label { font-size: 13px; color: var(--el-text-color-secondary); }
.hint { margin-top: 8px; }
.error { color: var(--el-color-danger); }
.pagination { display: flex; justify-content: flex-end; margin-top: 18px; }
.drawer-action { margin-top: 20px; }
</style>
