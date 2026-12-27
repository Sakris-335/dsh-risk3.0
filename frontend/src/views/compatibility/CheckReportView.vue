<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { getCheckRecordDetail } from '../../api/compatibility'
import { ApiHttpError } from '../../api/http'

import type {
  AlgorithmStatus,
  CheckConstraintSnapshot,
  CheckInputSnapshot,
  CheckRecordDetail,
  CheckRecordFindingItem,
  FindingType,
  HostCompatibility
} from '../../types/api'

interface MusEvidence {
  pluginVersionId?: number | string
  moduleName?: string
  constraint?: string
}

interface ManualEvidence {
  relationId?: number
  pluginVersionAId?: number
  pluginVersionBId?: number
  description?: string
  evidenceUrl?: string | null
}

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const errorMessage = ref('')
const record = ref<CheckRecordDetail | null>(null)

const inputSnapshot = ref<CheckInputSnapshot>({})
const constraintSnapshot = ref<CheckConstraintSnapshot>({})

function parseJson<T>(value: string | null | undefined, fallback: T): T {
  if (!value) {
    return fallback
  }

  try {
    return JSON.parse(value) as T
  } catch {
    return fallback
  }
}

function parseEvidence(item: CheckRecordFindingItem): Record<string, unknown> {
  return parseJson<Record<string, unknown>>(
    item.evidenceSnapshot,
    {}
  )
}

const algorithmStatus = computed<AlgorithmStatus | 'UNRECORDED'>(() => {
  // 优先使用历史记录中持久化的算法状态。
  const savedStatus = constraintSnapshot.value.algorithmStatus

  if (
    savedStatus === 'SAT' ||
    savedStatus === 'UNSAT' ||
    savedStatus === 'UNKNOWN'
  ) {
    return savedStatus
  }

  // 兼容 20.0-C 生成的报告链接。
  // 旧记录没有持久化算法状态时，允许读取原检查跳转时携带的 query。
  const queryStatus = String(route.query.algorithmStatus || '')

  if (
    queryStatus === 'SAT' ||
    queryStatus === 'UNSAT' ||
    queryStatus === 'UNKNOWN'
  ) {
    return queryStatus
  }

  // 老记录且 URL 不含算法状态时，不从综合 verdict 推测。
  return 'UNRECORDED'
})

const hostCompatibility = computed<HostCompatibility | 'UNRECORDED'>(() => {
  const value = constraintSnapshot.value.hostCompatibility

  if (
    value === 'SUPPORTED' ||
    value === 'UNSUPPORTED' ||
    value === 'UNKNOWN'
  ) {
    return value
  }

  const queryValue = String(route.query.hostCompatibility || '')

  if (
    queryValue === 'SUPPORTED' ||
    queryValue === 'UNSUPPORTED' ||
    queryValue === 'UNKNOWN'
  ) {
    return queryValue
  }

  return 'UNRECORDED'
})

const musMembers = computed(() => {
  if (!record.value) {
    return []
  }

  return record.value.findings
    .filter(item => item.findingType === 'CSP_UNSAT')
    .map(item => {
      const evidence = parseEvidence(item) as MusEvidence

      return {
        pluginVersionId: evidence.pluginVersionId ?? '—',
        moduleName: evidence.moduleName || item.dependencyName || '—',
        constraint: evidence.constraint || '—',
        message: item.message
      }
    })
})

const manualConflicts = computed(() => {
  if (!record.value) {
    return []
  }

  return record.value.findings
    .filter(item => item.findingType === 'MANUAL_MUTEX')
    .map(item => {
      const evidence = parseEvidence(item) as ManualEvidence

      return {
        relationId: evidence.relationId ?? '—',
        pluginVersionAId: evidence.pluginVersionAId ?? '—',
        pluginVersionBId: evidence.pluginVersionBId ?? '—',
        description: evidence.description || item.message,
        evidenceUrl: evidence.evidenceUrl || ''
      }
    })
})

const unknownItems = computed(() => {
  if (!record.value) {
    return []
  }

  const findingReasons = record.value.findings
    .filter(item => item.findingType === 'UNKNOWN' || item.findingType === 'PARSE_ERROR')
    .map(item => item.message)

  const snapshotReasons = [
    ...(constraintSnapshot.value.dependencyUnknownReasons || []),
    ...(constraintSnapshot.value.hostFindings || [])
      .filter(item => item.findingType === 'UNKNOWN')
      .map(item => item.message)
  ]

  return [...new Set([...findingReasons, ...snapshotReasons])]
})

const hostUnsupportedFindings = computed(() => {
  if (!record.value) {
    return []
  }

  return record.value.findings.filter(
    item => item.findingType === 'HOST_UNSUPPORTED'
  )
})

const otherFindings = computed(() => {
  if (!record.value) {
    return []
  }

  return record.value.findings.filter(
    item =>
      item.findingType !== 'CSP_UNSAT' &&
      item.findingType !== 'MANUAL_MUTEX' &&
      item.findingType !== 'UNKNOWN' &&
      item.findingType !== 'HOST_UNSUPPORTED' &&
      item.findingType !== 'PARSE_ERROR'
  )
})

function statusLabel(value: string): string {
  const labels: Record<string, string> = {
    SAT: 'SAT · 约束可满足',
    UNSAT: 'UNSAT · 约束不可满足',
    UNKNOWN: 'UNKNOWN · 现有信息不足',
    SUPPORTED: 'SUPPORTED · 宿主支持',
    UNSUPPORTED: 'UNSUPPORTED · 宿主不支持',
    MANUAL_MUTEX: '人工互斥',
    MIXED: '混合风险',
    UNRECORDED: '未记录'
  }

  return labels[value] || value
}

function statusType(
  value: string
): 'success' | 'danger' | 'warning' | 'info' {
  if (value === 'SAT' || value === 'SUPPORTED') {
    return 'success'
  }

  if (value === 'UNSAT' || value === 'UNSUPPORTED') {
    return 'danger'
  }

  if (value === 'UNKNOWN' || value === 'MIXED' || value === 'MANUAL_MUTEX') {
    return 'warning'
  }

  return 'info'
}

function handleRequestError(error: unknown) {
  if (error instanceof ApiHttpError) {
    if (error.status === 401) {
      errorMessage.value = '登录状态已失效，请重新登录。'
      return
    }

    if (error.status === 403) {
      errorMessage.value = '当前账号无权查看这条检查记录。'
      return
    }

    errorMessage.value = error.message
    return
  }

  errorMessage.value = error instanceof Error
    ? error.message
    : '检查报告加载失败'
}

async function loadReport() {
  const recordId = Number(route.params.id)

  if (!Number.isInteger(recordId) || recordId <= 0) {
    errorMessage.value = '检查记录 ID 无效'
    return
  }

  loading.value = true
  errorMessage.value = ''

  try {
    const result = await getCheckRecordDetail(recordId)

    record.value = result
    inputSnapshot.value = parseJson<CheckInputSnapshot>(
      result.inputSnapshot,
      {}
    )
    constraintSnapshot.value = parseJson<CheckConstraintSnapshot>(
      result.constraintSnapshot,
      {}
    )
  } catch (error) {
    handleRequestError(error)
  } finally {
    loading.value = false
  }
}

function backToCheck() {
  router.push({ name: 'CombinationCheck' })
}

onMounted(loadReport)
</script>

<template>
  <div v-loading="loading" class="report-page">
    <section class="page-heading">
      <div>
        <h1>组合检查报告</h1>
        <p>查看本次检查的算法结论、宿主兼容性和结构化冲突证据。</p>
      </div>

      <el-button @click="backToCheck">
        返回组合检查
      </el-button>
    </section>

    <el-alert
      v-if="errorMessage"
      type="error"
      :closable="false"
      show-icon
      :title="errorMessage"
    />

    <template v-if="record">
      <el-card shadow="never">
        <template #header>
          <div class="report-card-header">
            <strong>检查概要</strong>
            <el-tag type="info" effect="plain">
              记录 ID：{{ record.recordId }}
            </el-tag>
          </div>
        </template>

        <div class="status-grid">
          <div class="status-item">
            <span>算法状态</span>
            <el-tag :type="statusType(algorithmStatus)" size="large">
              {{ statusLabel(algorithmStatus) }}
            </el-tag>
          </div>

          <div class="status-item">
            <span>宿主兼容性</span>
            <el-tag :type="statusType(hostCompatibility)" size="large">
              {{ statusLabel(hostCompatibility) }}
            </el-tag>
          </div>

          <div class="status-item">
            <span>综合结论</span>
            <el-tag :type="statusType(record.verdict)" size="large">
              {{ statusLabel(record.verdict) }}
            </el-tag>
          </div>

          <div class="status-item">
            <span>检查耗时</span>
            <strong>{{ record.durationMs }} ms</strong>
          </div>
        </div>

        <el-descriptions
          :column="2"
          border
          class="record-descriptions"
        >
          <el-descriptions-item label="宿主版本">
            {{ record.dshVersion }}
          </el-descriptions-item>

          <el-descriptions-item label="插件数量">
            {{ record.pluginCount }}
          </el-descriptions-item>

          <el-descriptions-item label="解析器版本">
            {{ record.parserVersion }}
          </el-descriptions-item>

          <el-descriptions-item label="算法版本">
            {{ record.algorithmVersion }}
          </el-descriptions-item>

          <el-descriptions-item label="创建时间" :span="2">
            {{ record.createdAt }}
          </el-descriptions-item>
        </el-descriptions>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <strong>参与检查的插件版本</strong>
        </template>

        <el-table
          :data="record.items"
          stripe
          empty-text="没有插件记录"
        >
          <el-table-column
            prop="pluginVersionId"
            label="版本 ID"
            width="110"
          />
          <el-table-column
            prop="pluginName"
            label="插件名称"
            min-width="180"
          />
          <el-table-column
            prop="pluginVersion"
            label="插件版本"
            width="140"
          />
          <el-table-column
            prop="packageVersion"
            label="包版本"
            min-width="140"
          />
        </el-table>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="report-card-header">
            <strong>MUS 不可满足核心成员</strong>
            <el-tag
              :type="musMembers.length > 0 ? 'danger' : 'info'"
              effect="plain"
            >
              {{ musMembers.length }} 项
            </el-tag>
          </div>
        </template>

        <el-alert
          v-if="algorithmStatus === 'UNRECORDED'"
          type="info"
          :closable="false"
          title="当前报告链接未携带算法状态参数；MUS 成员仍以保存的冲突证据为准。"
        />

        <el-table
          v-if="musMembers.length > 0"
          :data="musMembers"
          stripe
        >
          <el-table-column
            prop="pluginVersionId"
            label="来源插件版本 ID"
            width="170"
          />
          <el-table-column
            prop="moduleName"
            label="冲突依赖模块"
            min-width="180"
          />
          <el-table-column
            prop="constraint"
            label="版本约束"
            min-width="200"
          />
          <el-table-column
            prop="message"
            label="说明"
            min-width="180"
          />
        </el-table>

        <el-empty
          v-else
          :image-size="65"
          description="本次记录没有保存 MUS 成员"
        />
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="report-card-header">
            <strong>已审核人工互斥关系</strong>
            <el-tag
              :type="manualConflicts.length > 0 ? 'danger' : 'info'"
              effect="plain"
            >
              {{ manualConflicts.length }} 项
            </el-tag>
          </div>
        </template>

        <el-table
          v-if="manualConflicts.length > 0"
          :data="manualConflicts"
          stripe
        >
          <el-table-column
            prop="relationId"
            label="关系 ID"
            width="100"
          />
          <el-table-column
            prop="pluginVersionAId"
            label="插件版本 A"
            width="130"
          />
          <el-table-column
            prop="pluginVersionBId"
            label="插件版本 B"
            width="130"
          />
          <el-table-column
            prop="description"
            label="关系说明"
            min-width="200"
          />
          <el-table-column label="证据链接" min-width="130">
            <template #default="{ row }">
              <a
                v-if="row.evidenceUrl"
                :href="row.evidenceUrl"
                target="_blank"
                rel="noopener noreferrer"
              >
                查看证据
              </a>
              <span v-else>—</span>
            </template>
          </el-table-column>
        </el-table>

        <el-empty
          v-else
          :image-size="65"
          description="本次未发现已审核人工互斥关系"
        />
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="report-card-header">
            <strong>未知项与宿主兼容性问题</strong>
            <el-tag
              :type="unknownItems.length + hostUnsupportedFindings.length > 0
                ? 'warning'
                : 'success'"
              effect="plain"
            >
              {{ unknownItems.length + hostUnsupportedFindings.length }} 项
            </el-tag>
          </div>
        </template>

        <el-alert
          v-for="(reason, index) in unknownItems"
          :key="`unknown-${index}`"
          class="finding-alert"
          type="warning"
          :closable="false"
          show-icon
          :title="reason"
        />

        <el-alert
          v-for="(finding, index) in hostUnsupportedFindings"
          :key="`host-${index}`"
          class="finding-alert"
          type="error"
          :closable="false"
          show-icon
          :title="finding.message"
        />

        <el-empty
          v-if="
            unknownItems.length === 0 &&
            hostUnsupportedFindings.length === 0
          "
          :image-size="65"
          description="没有记录未知项或宿主不支持问题"
        />
      </el-card>

      <el-card
        v-if="otherFindings.length > 0"
        shadow="never"
      >
        <template #header>
          <strong>其他检查发现</strong>
        </template>

        <el-table :data="otherFindings" stripe>
          <el-table-column
            prop="findingType"
            label="类型"
            width="160"
          />
          <el-table-column
            prop="severity"
            label="严重级别"
            width="120"
          />
          <el-table-column
            prop="message"
            label="说明"
            min-width="220"
          />
        </el-table>
      </el-card>
    </template>
  </div>
</template>

<style scoped>
.report-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.page-heading,
.report-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
}

.page-heading h1 {
  margin: 0 0 8px;
  font-size: 24px;
}

.page-heading p {
  margin: 0;
  color: var(--text-secondary);
  font-size: 13px;
}

.status-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 22px;
}

.status-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 12px;
  padding: 16px;
  border: 1px solid var(--border-color);
  border-radius: 8px;
}

.status-item > span {
  color: var(--text-secondary);
  font-size: 12px;
}

.status-item > strong {
  font-size: 20px;
}

.record-descriptions {
  margin-top: 12px;
}

.finding-alert {
  margin-bottom: 10px;
}

@media (max-width: 850px) {
  .status-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .page-heading {
    align-items: flex-start;
    flex-direction: column;
  }

  .status-grid {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
