<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { useAuthStore } from '../../stores/auth'
import {
  clearGuestCheckReport,
  getGuestCheckReport,
  type GuestCheckReport
} from '../../utils/guest-check-report'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const report = ref<GuestCheckReport | null>(null)

const algorithmStatus = computed(
  () => report.value?.result.algorithmStatus || 'UNKNOWN'
)

const hostCompatibility = computed(
  () => report.value?.result.hostCompatibility || 'UNKNOWN'
)

const verdict = computed(
  () => report.value?.result.verdict || 'UNKNOWN'
)

const findings = computed(
  () => report.value?.result.findings || []
)

const unknownReasons = computed(
  () => report.value?.result.unknownReasons || []
)

function loadReport() {
  report.value = getGuestCheckReport()
}

function statusLabel(value: string): string {
  const labels: Record<string, string> = {
    SAT: 'SAT · 约束可满足',
    UNSAT: 'UNSAT · 约束不可满足',
    UNKNOWN: 'UNKNOWN · 现有信息不足',
    SUPPORTED: 'SUPPORTED · 宿主支持',
    UNSUPPORTED: 'UNSUPPORTED · 宿主不支持',
    MANUAL_MUTEX: '人工互斥',
    MIXED: '混合风险'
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

  if (
    value === 'UNKNOWN' ||
    value === 'MIXED' ||
    value === 'MANUAL_MUTEX'
  ) {
    return 'warning'
  }

  return 'info'
}

function formatDate(value: string): string {
  if (!value) {
    return '—'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString()
}

function backToCheck() {
  router.push({
    name: 'CombinationCheck'
  })
}

function goToLogin() {
  router.push({
    name: 'Login',
    query: {
      redirect: route.fullPath
    }
  })
}

function discardReport() {
  clearGuestCheckReport()
  report.value = null
  ElMessage.success('临时报告已从当前浏览器会话中清除')
}

onMounted(loadReport)
</script>

<template>
  <div class="guest-report-page">
    <section class="page-heading">
      <div>
        <h1>组合检查报告</h1>
        <p>
          本报告由访客本次计算生成，仅保存在当前浏览器标签页会话中。
        </p>
      </div>

      <el-tag type="info" effect="plain">
        访客临时报告
      </el-tag>
    </section>

    <template v-if="report">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="临时计算结果：本报告没有保存为系统检查记录，不会出现在检查历史中。关闭当前浏览器标签页或清除会话数据后，报告将无法恢复。"
      />

      <el-card shadow="never">
        <template #header>
          <div class="report-card-header">
            <strong>检查概要</strong>
            <el-tag type="info" effect="plain">
              未生成持久化记录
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
            <el-tag :type="statusType(verdict)" size="large">
              {{ statusLabel(verdict) }}
            </el-tag>
          </div>

          <div class="status-item">
            <span>计算耗时</span>
            <strong>{{ report.result.durationMs }} ms</strong>
          </div>
        </div>

        <el-descriptions
          :column="2"
          border
          class="report-descriptions"
        >
          <el-descriptions-item label="宿主版本">
            {{ report.hostVersion }}
          </el-descriptions-item>

          <el-descriptions-item label="插件数量">
            {{ report.selectedPlugins.length }}
          </el-descriptions-item>

          <el-descriptions-item label="计算时间" :span="2">
            {{ formatDate(report.createdAt) }}
          </el-descriptions-item>

          <el-descriptions-item label="结果说明" :span="2">
            {{ report.result.message || '本次组合检查已完成' }}
          </el-descriptions-item>
        </el-descriptions>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="report-card-header">
            <strong>参与检查的插件版本</strong>
            <el-tag type="info" effect="plain">
              {{ report.selectedPlugins.length }} 项
            </el-tag>
          </div>
        </template>

        <el-table
          :data="report.selectedPlugins"
          stripe
          empty-text="没有插件数据"
        >
          <el-table-column
            prop="pluginName"
            label="插件名称"
            min-width="180"
          />

          <el-table-column
            prop="version"
            label="插件版本"
            width="140"
          />

          <el-table-column
            prop="packageVersion"
            label="包版本"
            min-width="140"
          />

          <el-table-column
            prop="id"
            label="插件版本 ID"
            width="130"
          />
        </el-table>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="report-card-header">
            <strong>未知项与信息不足原因</strong>
            <el-tag
              :type="unknownReasons.length > 0 ? 'warning' : 'success'"
              effect="plain"
            >
              {{ unknownReasons.length }} 项
            </el-tag>
          </div>
        </template>

        <el-alert
          v-for="(reason, index) in unknownReasons"
          :key="`unknown-${index}`"
          class="finding-alert"
          type="warning"
          :closable="false"
          show-icon
          :title="reason"
        />

        <el-empty
          v-if="unknownReasons.length === 0"
          :image-size="65"
          description="没有返回额外的未知项原因"
        />
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="report-card-header">
            <strong>结构化检查发现</strong>
            <el-tag type="info" effect="plain">
              {{ findings.length }} 项
            </el-tag>
          </div>
        </template>

        <el-table
          :data="findings"
          stripe
          empty-text="本次没有返回结构化检查发现"
        >
          <el-table-column
            prop="findingType"
            label="发现类型"
            width="180"
          />

          <el-table-column
            prop="dependencyName"
            label="依赖模块"
            min-width="150"
          >
            <template #default="{ row }">
              {{ row.dependencyName || '—' }}
            </template>
          </el-table-column>

          <el-table-column
            prop="severity"
            label="严重级别"
            width="110"
          >
            <template #default="{ row }">
              <el-tag
                :type="
                  row.severity === 'HIGH'
                    ? 'danger'
                    : row.severity === 'MEDIUM'
                      ? 'warning'
                      : 'info'
                "
                effect="plain"
              >
                {{ row.severity }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column
            prop="message"
            label="说明"
            min-width="260"
          />
        </el-table>

        <el-alert
          v-if="findings.length > 0"
          class="finding-alert"
          type="info"
          :closable="false"
          title="以上发现来自本次匿名计算响应。访客报告不提供数据库记录详情查询。"
        />
      </el-card>

      <div class="report-actions">
        <el-button @click="backToCheck">
          返回组合检查
        </el-button>

        <el-button
          v-if="!authStore.isAuthenticated"
          type="primary"
          @click="goToLogin"
        >
          登录系统
        </el-button>

        <el-button
          type="danger"
          plain
          @click="discardReport"
        >
          清除临时报告
        </el-button>
      </div>
    </template>

    <template v-else>
      <el-empty
        :image-size="110"
        description="当前浏览器会话中没有可恢复的访客检查报告"
      >
        <template #default>
          <p class="empty-description">
            临时报告可能已被清除，或者你是在另一个浏览器标签页中打开了此链接。
            请返回组合检查页重新执行计算。
          </p>

          <el-button
            type="primary"
            @click="backToCheck"
          >
            返回组合检查
          </el-button>
        </template>
      </el-empty>
    </template>
  </div>
</template>

<style scoped>
.guest-report-page {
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
  line-height: 1.7;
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

.report-descriptions {
  margin-top: 12px;
}

.finding-alert {
  margin-bottom: 10px;
}

.report-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 10px;
}

.empty-description {
  max-width: 460px;
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.8;
  text-align: center;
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

  .report-actions {
    justify-content: flex-start;
  }
}
</style>