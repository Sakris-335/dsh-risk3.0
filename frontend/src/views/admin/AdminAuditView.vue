<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { getAdminAuditLogs } from '../../api/admin-review-audit'
import { ApiHttpError } from '../../api/http'

import type { AuditLog, PageResponse } from '../../types/api'

const loading = ref(false)
const errorMessage = ref('')

const logs = ref<AuditLog[]>([])
const page = ref(0)
const size = ref(10)
const total = ref(0)

const operatorId = ref<number | undefined>()
const action = ref('')
const targetType = ref('')
const targetId = ref<number | undefined>()
const dateRange = ref<string[]>([])

const selectedLog = ref<AuditLog | null>(null)
const detailVisible = ref(false)

function formatTime(value: string | null | undefined): string {
  if (!value) return '—'

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value

  return date.toLocaleString()
}

function showError(error: unknown) {
  errorMessage.value =
    error instanceof ApiHttpError
      ? error.message
      : '审计日志加载失败'

  ElMessage.error(errorMessage.value)
}

async function loadLogs() {
  loading.value = true
  errorMessage.value = ''

  try {
    const result: PageResponse<AuditLog> = await getAdminAuditLogs({
      page: page.value,
      size: size.value,
      operatorId: operatorId.value,
      action: action.value.trim() || undefined,
      targetId: targetId.value,
      targetType: targetType.value || undefined,
      startTime: dateRange.value.length === 2
        ? dateRange.value[0]
        : undefined,
      endTime: dateRange.value.length === 2
        ? dateRange.value[1]
        : undefined
    })

    logs.value = result.content
    total.value = result.totalElements
  } catch (error) {
    logs.value = []
    total.value = 0
    showError(error)
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  page.value = 0
  loadLogs()
}

function resetFilters() {
  operatorId.value = undefined
  action.value = ''
  targetType.value = ''
  targetId.value = undefined
  dateRange.value = []
  page.value = 0
  loadLogs()
}

function openDetail(row: AuditLog) {
  selectedLog.value = row
  detailVisible.value = true
}

function onPageChange(value: number) {
  page.value = value - 1
  loadLogs()
}

function onSizeChange(value: number) {
  size.value = value
  page.value = 0
  loadLogs()
}

onMounted(loadLogs)
</script>

<template>
  <div class="page">
    <div class="heading">
      <div>
        <h2>操作审计</h2>
        <p>查询管理员及业务操作产生的审计记录，支持分页和多条件筛选。</p>
      </div>

      <el-button :loading="loading" @click="loadLogs">
        刷新
      </el-button>
    </div>

    <el-card>
      <div class="filters">
        <div class="field date-field">
          <label>操作时间</label>
          <el-date-picker
            v-model="dateRange"
            type="datetimerange"
            value-format="YYYY-MM-DDTHH:mm:ss"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            clearable
          />
        </div>

        <div class="field">
          <label>操作者 ID</label>
          <el-input-number
            v-model="operatorId"
            :min="1"
            :precision="0"
            controls-position="right"
            placeholder="操作者 ID"
          />
        </div>

        <div class="field">
          <label>动作标识</label>
          <el-input
            v-model="action"
            clearable
            placeholder="如 REVIEW.APPROVE"
            style="width: 190px"
          />
        </div>

        <div class="field">
          <label>对象类型</label>
          <el-input
            v-model="targetType"
            clearable
            placeholder="如 PLUGIN、CLAIM"
            style="width: 180px"
          />
        </div>

        <div class="field">
          <label>对象 ID</label>
          <el-input-number
            v-model="targetId"
            :min="1"
            :precision="0"
            controls-position="right"
            placeholder="对象 ID"
          />
        </div>

        <div class="filter-actions">
          <el-button type="primary" @click="applyFilters">
            查询
          </el-button>
          <el-button @click="resetFilters">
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
        <div class="card-header">
          <strong>审计记录</strong>
          <span class="muted">共 {{ total }} 条</span>
        </div>
      </template>

      <el-table
        v-loading="loading"
        :data="logs"
        stripe
        row-key="id"
        empty-text="没有符合条件的审计记录"
      >
        <el-table-column prop="id" label="记录 ID" width="95" />

        <el-table-column
          prop="operatorUsername"
          label="操作者"
          min-width="130"
        >
          <template #default="{ row }">
            {{ row.operatorUsername || '系统操作' }}
            <span class="muted" v-if="row.operatorId">
              (#{{ row.operatorId }})
            </span>
          </template>
        </el-table-column>

        <el-table-column prop="action" label="动作" min-width="180">
          <template #default="{ row }">
            <el-tag effect="plain">{{ row.action }}</el-tag>
          </template>
        </el-table-column>

        <el-table-column
          prop="targetType"
          label="对象类型"
          min-width="145"
        />

        <el-table-column prop="targetId" label="对象 ID" width="100">
          <template #default="{ row }">
            {{ row.targetId ?? '—' }}
          </template>
        </el-table-column>

        <el-table-column
          prop="detailSummary"
          label="操作摘要"
          min-width="220"
          show-overflow-tooltip
        />

        <el-table-column label="操作时间" min-width="180">
          <template #default="{ row }">
            {{ formatTime(row.createdAt) }}
          </template>
        </el-table-column>

        <el-table-column label="操作" fixed="right" width="100">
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
          background
          layout="total, sizes, prev, pager, next"
          :current-page="page + 1"
          :page-size="size"
          :page-sizes="[10, 20, 50]"
          :total="total"
          @current-change="onPageChange"
          @size-change="onSizeChange"
        />
      </div>
    </el-card>

    <el-drawer
      v-model="detailVisible"
      title="审计记录详情"
      size="560px"
    >
      <template v-if="selectedLog">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="记录 ID">
            {{ selectedLog.id }}
          </el-descriptions-item>

          <el-descriptions-item label="操作者">
            {{ selectedLog.operatorUsername || '系统操作' }}
          </el-descriptions-item>

          <el-descriptions-item label="操作者 ID">
            {{ selectedLog.operatorId ?? '—' }}
          </el-descriptions-item>

          <el-descriptions-item label="动作标识">
            <el-tag effect="plain">{{ selectedLog.action }}</el-tag>
          </el-descriptions-item>

          <el-descriptions-item label="对象类型">
            {{ selectedLog.targetType || '—' }}
          </el-descriptions-item>

          <el-descriptions-item label="对象 ID">
            {{ selectedLog.targetId ?? '—' }}
          </el-descriptions-item>

          <el-descriptions-item label="操作时间">
            {{ formatTime(selectedLog.createdAt) }}
          </el-descriptions-item>

          <el-descriptions-item label="来源 IP">
            {{ selectedLog.clientIp || '—' }}
          </el-descriptions-item>

          <el-descriptions-item label="操作摘要">
            <div class="detail-summary">
              {{ selectedLog.detailSummary || '暂无摘要' }}
            </div>
          </el-descriptions-item>
        </el-descriptions>
      </template>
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

.date-field {
  min-width: 340px;
}

.filter-actions {
  display: flex;
  gap: 8px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}

.detail-summary {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.7;
}
</style>