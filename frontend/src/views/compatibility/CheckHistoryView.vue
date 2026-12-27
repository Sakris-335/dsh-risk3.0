<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import { getCheckRecordPage } from '../../api/compatibility'
import { ApiHttpError } from '../../api/http'

import type {
  CheckRecordSummary,
  CheckVerdict
} from '../../types/api'

const router = useRouter()

const loading = ref(false)
const errorMessage = ref('')
const records = ref<CheckRecordSummary[]>([])

const currentPage = ref(1)
const pageSize = ref(10)
const total = ref(0)

function verdictLabel(verdict: CheckVerdict): string {
  const labels: Record<CheckVerdict, string> = {
    SAT: '约束可满足',
    UNSAT: '约束不可满足',
    MANUAL_MUTEX: '人工互斥',
    MIXED: '混合风险',
    UNKNOWN: '未知'
  }

  return labels[verdict] || verdict
}

function verdictType(
  verdict: CheckVerdict
): 'success' | 'danger' | 'warning' | 'info' {
  if (verdict === 'SAT') {
    return 'success'
  }

  if (verdict === 'UNSAT') {
    return 'danger'
  }

  if (
    verdict === 'MANUAL_MUTEX' ||
    verdict === 'MIXED' ||
    verdict === 'UNKNOWN'
  ) {
    return 'warning'
  }

  return 'info'
}

function formatDate(value: string): string {
  if (!value) {
    return '—'
  }

  const date = new Date(value.replace(' ', 'T'))

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString()
}

function formatDuration(value: number | null): string {
  if (value === null || value === undefined) {
    return '—'
  }

  return `${value} ms`
}

function handleRequestError(error: unknown) {
  if (error instanceof ApiHttpError) {
    if (error.status === 401) {
      errorMessage.value = '登录状态已失效，请重新登录后查看检查历史。'
      return
    }

    if (error.status === 403) {
      errorMessage.value = '当前账号没有查看检查历史的权限。'
      return
    }

    errorMessage.value = error.message || '检查历史加载失败'
    return
  }

  errorMessage.value = error instanceof Error
    ? error.message
    : '检查历史加载失败，请稍后重试'
}

async function loadHistory() {
  loading.value = true
  errorMessage.value = ''

  try {
    const result = await getCheckRecordPage(
      currentPage.value - 1,
      pageSize.value
    )

    records.value = result.content || []
    total.value = result.totalElements
  } catch (error) {
    records.value = []
    total.value = 0
    handleRequestError(error)
  } finally {
    loading.value = false
  }
}

function handlePageChange(page: number) {
  currentPage.value = page
  loadHistory()
}

function handleSizeChange(size: number) {
  pageSize.value = size
  currentPage.value = 1
  loadHistory()
}

function openReport(record: CheckRecordSummary) {
  router.push({
    name: 'CheckReport',
    params: {
      id: record.recordId
    }
  })
}

function startNewCheck() {
  router.push({
    name: 'CombinationCheck'
  })
}

onMounted(loadHistory)
</script>

<template>
  <div class="history-page">
    <section class="page-heading">
      <div>
        <h1>检查历史</h1>
        <p>
          查看已保存的插件组合检查记录及历史报告。
          普通用户只能查看自己的记录。
        </p>
      </div>

      <el-button type="primary" @click="startNewCheck">
        新建组合检查
      </el-button>
    </section>

    <el-alert
      v-if="errorMessage"
      type="error"
      :closable="false"
      show-icon
      :title="errorMessage"
      class="history-error"
    />

    <el-card shadow="never">
      <template #header>
        <div class="history-card-header">
          <strong>历史记录列表</strong>
          <span class="total-label">
            共 {{ total }} 条记录
          </span>
        </div>
      </template>

      <div v-loading="loading">
        <el-table
          :data="records"
          stripe
          empty-text="暂无检查历史记录"
          @row-click="openReport"
        >
          <el-table-column
            prop="recordId"
            label="记录 ID"
            width="100"
          />

          <el-table-column
            prop="dshVersion"
            label="宿主版本"
            min-width="130"
          />

          <el-table-column
            prop="pluginCount"
            label="插件数量"
            width="100"
          />

          <el-table-column
            label="综合结论"
            min-width="150"
          >
            <template #default="{ row }">
              <el-tag
                :type="verdictType(row.verdict)"
                effect="plain"
              >
                {{ verdictLabel(row.verdict) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column
            prop="algorithmVersion"
            label="算法版本"
            width="120"
          />

          <el-table-column
            label="检查耗时"
            width="120"
          >
            <template #default="{ row }">
              {{ formatDuration(row.durationMs) }}
            </template>
          </el-table-column>

          <el-table-column
            label="创建时间"
            min-width="180"
          >
            <template #default="{ row }">
              {{ formatDate(row.createdAt) }}
            </template>
          </el-table-column>

          <el-table-column
            label="操作"
            width="110"
            fixed="right"
          >
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click.stop="openReport(row)"
              >
                查看报告
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-empty
          v-if="!loading && !errorMessage && records.length === 0"
          description="暂无检查历史记录，可以先执行一次组合检查"
        >
          <el-button type="primary" @click="startNewCheck">
            开始组合检查
          </el-button>
        </el-empty>

        <div
          v-if="total > 0"
          class="pagination"
        >
          <el-pagination
            background
            :current-page="currentPage"
            :page-size="pageSize"
            :page-sizes="[10, 20, 50, 100]"
            :total="total"
            layout="total, sizes, prev, pager, next, jumper"
            @current-change="handlePageChange"
            @size-change="handleSizeChange"
          />
        </div>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.history-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.page-heading,
.history-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

.page-heading h1 {
  margin: 0 0 8px;
  font-size: 24px;
}

.page-heading p {
  margin: 0;
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.7;
}

.total-label {
  color: var(--text-secondary);
  font-size: 13px;
}

.history-error {
  margin-bottom: 2px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 20px;
}

:deep(.el-table__row) {
  cursor: pointer;
}

@media (max-width: 650px) {
  .page-heading {
    align-items: flex-start;
    flex-direction: column;
  }

  .pagination {
    justify-content: flex-start;
    overflow-x: auto;
  }
}
</style>
