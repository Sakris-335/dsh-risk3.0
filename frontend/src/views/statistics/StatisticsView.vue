<script setup lang="ts">
import {
  computed,
  nextTick,
  onBeforeUnmount,
  onMounted,
  ref,
  watch
} from 'vue'

import * as echarts from 'echarts'
import type { ECharts, EChartsOption } from 'echarts'

import { ElMessage } from 'element-plus'

import { getPublicConstraintStatistics } from '../../api/statistics'

import type {
  PublicConstraintStatistics,
  StatisticsCountItem
} from '../../types/api'

const loading = ref(false)
const loadError = ref('')
const statistics = ref<PublicConstraintStatistics | null>(null)

const parseChartElement = ref<HTMLDivElement | null>(null)
const moduleChartElement = ref<HTMLDivElement | null>(null)
const conflictChartElement = ref<HTMLDivElement | null>(null)
const musChartElement = ref<HTMLDivElement | null>(null)
const verdictChartElement = ref<HTMLDivElement | null>(null)
const duplicateChartElement = ref<HTMLDivElement | null>(null)

let charts: ECharts[] = []

const data = computed(() => statistics.value)

const algorithm = computed(
  () => data.value?.algorithmPerformance ?? null
)

const parseTotal = computed(() =>
  (data.value?.parseStatusDistribution ?? [])
    .reduce((sum, item) => sum + item.count, 0)
)

const checkTotal = computed(() =>
  (data.value?.checkVerdictDistribution ?? [])
    .reduce((sum, item) => sum + item.count, 0)
)

const hasParseData = computed(() => parseTotal.value > 0)

const hasModuleData = computed(() =>
  (data.value?.dependencyModuleDistribution ?? []).length > 0
)

const hasConflictData = computed(() =>
  (data.value?.conflictTypeDistribution ?? [])
    .some(item => item.count > 0)
)

const hasMusData = computed(() =>
  (data.value?.musSizeDistribution ?? [])
    .some(item => item.count > 0)
)

const hasVerdictData = computed(() => checkTotal.value > 0)

const hasDuplicateData = computed(() =>
  (data.value?.duplicatePluginNameGroups ?? []).length > 0
)

const ecosystemCards = computed(() => {
  const item = data.value

  if (!item) {
    return []
  }

  return [
    {
      label: '已发布插件',
      value: item.publishedPlugins,
      description: '当前公开发布状态的插件'
    },
    {
      label: '有效插件版本',
      value: item.activePluginVersions,
      description: '已发布插件下的有效版本'
    },
    {
      label: '依赖声明总数',
      value: item.totalDependencyDeclarations,
      description: '公开有效版本中的依赖声明'
    },
    {
      label: '已审核冲突候选',
      value: item.verifiedConflictCandidates,
      description: '最新正式分析任务中的公开候选'
    }
  ]
})

function formatNumber(value: number | null | undefined): string {
  if (value === null || value === undefined) {
    return '—'
  }

  return value.toLocaleString()
}

function formatPercent(value: number): string {
  if (!Number.isFinite(value)) {
    return '0.00%'
  }

  return `${(value * 100).toFixed(2)}%`
}

function formatDate(value: string | null | undefined): string {
  if (!value) {
    return '—'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString()
}

function disposeCharts() {
  charts.forEach(chart => chart.dispose())
  charts = []
}

function mountChart(
  element: HTMLDivElement | null,
  option: EChartsOption
) {
  if (!element) {
    return
  }

  const chart = echarts.init(element)
  chart.setOption(option)
  charts.push(chart)
}

function makeBarOption(
  labels: string[],
  values: number[],
  seriesName: string
): EChartsOption {
  return {
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'shadow'
      }
    },
    grid: {
      left: 110,
      right: 35,
      top: 20,
      bottom: 25,
      containLabel: false
    },
    xAxis: {
      type: 'value',
      minInterval: 1
    },
    yAxis: {
      type: 'category',
      data: labels,
      axisLabel: {
        width: 100,
        overflow: 'truncate'
      }
    },
    series: [
      {
        name: seriesName,
        type: 'bar',
        barMaxWidth: 24,
        data: values,
        label: {
          show: true,
          position: 'right'
        },
        itemStyle: {
          borderRadius: [0, 5, 5, 0]
        }
      }
    ]
  }
}

function makePieOption(
  items: StatisticsCountItem[]
): EChartsOption {
  return {
    tooltip: {
      trigger: 'item',
      formatter: '{b}: {c} ({d}%)'
    },
    legend: {
      bottom: 0,
      type: 'scroll'
    },
    series: [
      {
        name: '数量',
        type: 'pie',
        radius: ['38%', '68%'],
        center: ['50%', '43%'],
        avoidLabelOverlap: true,
        itemStyle: {
          borderRadius: 5,
          borderColor: '#fff',
          borderWidth: 2
        },
        label: {
          formatter: '{b}\n{c}'
        },
        data: items.map(item => ({
          name: item.key,
          value: item.count
        }))
      }
    ]
  }
}

function renderCharts() {
  disposeCharts()

  const item = data.value

  if (!item) {
    return
  }

  if (item.parseStatusDistribution.some(row => row.count > 0)) {
    mountChart(
      parseChartElement.value,
      makePieOption(item.parseStatusDistribution)
    )
  }

  if (item.dependencyModuleDistribution.length > 0) {
    mountChart(
      moduleChartElement.value,
      makeBarOption(
        item.dependencyModuleDistribution.map(row => row.dependencyName),
        item.dependencyModuleDistribution.map(row => row.pluginVersionCount),
        '涉及插件版本数'
      )
    )
  }

  if (item.conflictTypeDistribution.some(row => row.count > 0)) {
    mountChart(
      conflictChartElement.value,
      makePieOption(item.conflictTypeDistribution)
    )
  }

  if (item.musSizeDistribution.some(row => row.count > 0)) {
    mountChart(
      musChartElement.value,
      makeBarOption(
        item.musSizeDistribution.map(row => `${row.key} 个成员`),
        item.musSizeDistribution.map(row => row.count),
        '候选数量'
      )
    )
  }

  if (item.checkVerdictDistribution.some(row => row.count > 0)) {
    mountChart(
      verdictChartElement.value,
      makeBarOption(
        item.checkVerdictDistribution.map(row => row.key),
        item.checkVerdictDistribution.map(row => row.count),
        '检查记录数'
      )
    )
  }

  if (item.duplicatePluginNameGroups.length > 0) {
    mountChart(
      duplicateChartElement.value,
      makeBarOption(
        item.duplicatePluginNameGroups.map(row => row.pluginName),
        item.duplicatePluginNameGroups.map(row => row.pluginCount),
        '同名插件数量'
      )
    )
  }
}

async function loadStatistics() {
  loading.value = true
  loadError.value = ''

  try {
    statistics.value = await getPublicConstraintStatistics()

    await nextTick()
    renderCharts()
  } catch (error) {
    statistics.value = null
    disposeCharts()

    loadError.value = error instanceof Error
      ? error.message
      : '统计数据加载失败'

    ElMessage.error(loadError.value)
  } finally {
    loading.value = false
  }
}

function handleResize() {
  charts.forEach(chart => chart.resize())
}

watch(
  statistics,
  async () => {
    await nextTick()
    renderCharts()
  }
)

onMounted(() => {
  window.addEventListener('resize', handleResize)
  loadStatistics()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  disposeCharts()
})
</script>

<template>
  <div
    class="statistics-page"
    v-loading="loading"
  >
    <section class="page-header">
      <div>
        <div class="eyebrow">PUBLIC ECOSYSTEM ANALYTICS</div>
        <h1>生态与算法统计</h1>
        <p>
          展示公开插件生态规模、依赖约束解析情况、
          冲突候选分布及正式分析任务的算法性能指标。
        </p>
      </div>

      <div class="header-actions">
        <el-tag
          v-if="data"
          type="success"
          effect="plain"
        >
          公开统计
        </el-tag>

        <el-button
          :loading="loading"
          @click="loadStatistics"
        >
          刷新数据
        </el-button>
      </div>
    </section>

    <el-alert
      v-if="loadError"
      title="统计数据加载失败"
      :description="loadError"
      type="error"
      show-icon
      :closable="false"
    />

    <template v-if="data">
      <div class="generated-at">
        统计生成时间：{{ formatDate(data.generatedAt) }}
      </div>

      <!-- 生态规模 -->
      <section class="section-block">
        <div class="section-heading">
          <div>
            <h2>生态规模</h2>
            <p>当前公开插件和有效版本的总体规模</p>
          </div>
        </div>

        <div class="metric-grid">
          <div
            v-for="item in ecosystemCards"
            :key="item.label"
            class="metric-card"
          >
            <span class="metric-label">{{ item.label }}</span>
            <strong class="metric-value">
              {{ formatNumber(item.value) }}
            </strong>
            <span class="metric-description">
              {{ item.description }}
            </span>
          </div>
        </div>
      </section>

      <!-- 覆盖率 -->
      <section class="section-block">
        <div class="section-heading">
          <div>
            <h2>生态覆盖率</h2>
            <p>以有效公开插件版本数作为覆盖率分母</p>
          </div>
        </div>

        <div class="coverage-grid">
          <div class="coverage-card">
            <div class="coverage-top">
              <div>
                <h3>宿主兼容声明覆盖率</h3>
                <p>至少具有一条有效宿主兼容声明的版本占比</p>
              </div>
              <strong>
                {{ formatPercent(data.hostCompatibilityCoverageRate) }}
              </strong>
            </div>

            <el-progress
              :percentage="Math.min(100, Math.max(0, data.hostCompatibilityCoverageRate * 100))"
              :stroke-width="12"
              :format="() => formatPercent(data?.hostCompatibilityCoverageRate ?? 0)"
            />

            <div class="coverage-detail">
              <span>
                已覆盖版本
                {{ formatNumber(data.versionsWithHostCompatibilityClaims) }}
              </span>
              <span>
                有效版本总数
                {{ formatNumber(data.activePluginVersions) }}
              </span>
            </div>
          </div>

          <div class="coverage-card">
            <div class="coverage-top">
              <div>
                <h3>依赖解析覆盖率</h3>
                <p>至少具有一条成功解析依赖声明的版本占比</p>
              </div>
              <strong>
                {{ formatPercent(data.dependencyCoverageRate) }}
              </strong>
            </div>

            <el-progress
              :percentage="Math.min(100, Math.max(0, data.dependencyCoverageRate * 100))"
              :stroke-width="12"
              :format="() => formatPercent(data?.dependencyCoverageRate ?? 0)"
              status="success"
            />

            <div class="coverage-detail">
              <span>
                已覆盖版本
                {{ formatNumber(data.versionsWithParsedDependencies) }}
              </span>
              <span>
                有效版本总数
                {{ formatNumber(data.activePluginVersions) }}
              </span>
            </div>
          </div>
        </div>
      </section>

      <!-- 依赖解析 -->
      <section class="section-block">
        <div class="section-heading">
          <div>
            <h2>依赖解析统计</h2>
            <p>
              依赖声明总数：{{ formatNumber(data.totalDependencyDeclarations) }}
            </p>
          </div>
        </div>

        <div class="chart-grid">
          <div class="chart-card">
            <div class="chart-heading">
              <h3>依赖解析状态分布</h3>
              <span>按依赖声明数量统计</span>
            </div>

            <div
              v-if="hasParseData"
              ref="parseChartElement"
              class="chart-container"
            ></div>

            <el-empty
              v-else
              :image-size="72"
              description="暂无依赖解析记录"
            />
          </div>

          <div class="chart-card">
            <div class="chart-heading">
              <h3>依赖模块分布</h3>
              <span>按涉及的不同插件版本数统计，最多展示 12 项</span>
            </div>

            <div
              v-if="hasModuleData"
              ref="moduleChartElement"
              class="chart-container chart-container-tall"
            ></div>

            <el-empty
              v-else
              :image-size="72"
              description="暂无依赖模块数据"
            />
          </div>
        </div>
      </section>

      <!-- 冲突与 MUS -->
      <section class="section-block">
        <div class="section-heading">
          <div>
            <h2>冲突候选与 MUS 统计</h2>
            <p>
              统计最新正式分析任务中满足公开条件的已审核冲突候选
            </p>
          </div>

          <el-tag
            type="info"
            effect="plain"
          >
            {{ formatNumber(data.verifiedConflictCandidates) }} 个公开候选
          </el-tag>
        </div>

        <div class="chart-grid">
          <div class="chart-card">
            <div class="chart-heading">
              <h3>冲突类型分布</h3>
              <span>仅统计公开且已审核候选</span>
            </div>

            <div
              v-if="hasConflictData"
              ref="conflictChartElement"
              class="chart-container"
            ></div>

            <el-empty
              v-else
              :image-size="72"
              description="当前没有公开的已审核冲突候选"
            />
          </div>

          <div class="chart-card">
            <div class="chart-heading">
              <h3>MUS 成员规模分布</h3>
              <span>按每个冲突候选的成员数量分组</span>
            </div>

            <div
              v-if="hasMusData"
              ref="musChartElement"
              class="chart-container"
            ></div>

            <el-empty
              v-else
              :image-size="72"
              description="暂无可公开展示的 MUS 规模数据"
            />
          </div>
        </div>
      </section>

      <!-- 检查结论 -->
      <section class="section-block">
        <div class="section-heading">
          <div>
            <h2>检查结论分布</h2>
            <p>
              历史组合检查记录的聚合结论，不展示单条检查记录
            </p>
          </div>

          <el-tag type="info" effect="plain">
            {{ formatNumber(checkTotal) }} 条检查记录
          </el-tag>
        </div>

        <div class="chart-card">
          <div
            v-if="hasVerdictData"
            ref="verdictChartElement"
            class="chart-container chart-container-medium"
          ></div>

          <el-empty
            v-else
            :image-size="72"
            description="暂无历史检查结论数据"
          />
        </div>
      </section>

      <!-- 算法性能 -->
      <section class="section-block">
        <div class="section-heading">
          <div>
            <h2>算法性能统计</h2>
            <p>取最新正式分析任务的聚合指标</p>
          </div>
        </div>

        <template v-if="algorithm?.available">
          <div class="algorithm-meta">
            <span>数据集版本：{{ algorithm.datasetVersion || '—' }}</span>
            <span>解析器版本：{{ algorithm.parserVersion || '—' }}</span>
            <span>算法版本：{{ algorithm.algorithmVersion || '—' }}</span>
            <span>统计采样时间：{{ formatDate(algorithm.sampledAt) }}</span>
          </div>

          <div class="metric-grid algorithm-grid">
            <div class="metric-card">
              <span class="metric-label">分析插件数</span>
              <strong class="metric-value">
                {{ formatNumber(algorithm.pluginCount) }}
              </strong>
            </div>

            <div class="metric-card">
              <span class="metric-label">已解析依赖数</span>
              <strong class="metric-value">
                {{ formatNumber(algorithm.parsedDependencyCount) }}
              </strong>
            </div>

            <div class="metric-card">
              <span class="metric-label">未知依赖数</span>
              <strong class="metric-value">
                {{ formatNumber(algorithm.unknownDependencyCount) }}
              </strong>
            </div>

            <div class="metric-card">
              <span class="metric-label">求解调用次数</span>
              <strong class="metric-value">
                {{ formatNumber(algorithm.solverInvocationCount) }}
              </strong>
            </div>

            <div class="metric-card">
              <span class="metric-label">生成候选数</span>
              <strong class="metric-value">
                {{ formatNumber(algorithm.generatedCandidateCount) }}
              </strong>
            </div>

            <div class="metric-card">
              <span class="metric-label">分析耗时</span>
              <strong class="metric-value">
                {{ algorithm.durationMs === null
                  ? '—'
                  : `${formatNumber(algorithm.durationMs)} ms` }}
              </strong>
            </div>
          </div>
        </template>

        <el-empty
          v-else
          :image-size="80"
          description="暂无正式分析任务的性能数据"
        >
          <p class="empty-hint">
            当前没有可公开展示的正式分析任务。完成一次正式分析后，
            此处将展示数据集、解析器、算法版本及聚合性能指标。
          </p>
        </el-empty>
      </section>

      <!-- 同名插件 -->
      <section class="section-block">
        <div class="section-heading">
          <div>
            <h2>同名插件分组</h2>
            <p>按插件名称归并统计，最多展示 12 组</p>
          </div>
        </div>

        <div class="chart-card">
          <div
            v-if="hasDuplicateData"
            ref="duplicateChartElement"
            class="chart-container chart-container-tall"
          ></div>

          <el-empty
            v-else
            :image-size="72"
            description="当前没有同名插件分组"
          />
        </div>
      </section>

      <div class="statistics-note">
        <el-icon><InfoFilled /></el-icon>
        <span>
          本页面展示公开统计聚合结果，不包含用户信息、审核人、
          内部分析任务 ID、原始证据快照、私有插件明细或错误详情。
          统计数据反映已登记元数据，不代表插件运行时兼容性。
        </span>
      </div>
    </template>

    <el-empty
      v-else-if="!loading && !loadError"
      description="暂无统计数据"
    />
  </div>
</template>

<style scoped>
.statistics-page {
  display: flex;
  flex-direction: column;
  gap: 24px;
  min-width: 0;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 20px;
  padding: 28px 30px;
  border: 1px solid #e8edf5;
  border-radius: 14px;
  background: #fff;
}

.eyebrow {
  margin-bottom: 10px;
  color: #64748b;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 1.5px;
}

.page-header h1 {
  margin: 0;
  color: #172033;
  font-size: 26px;
  font-weight: 700;
}

.page-header p {
  max-width: 720px;
  margin: 12px 0 0;
  color: #64748b;
  font-size: 14px;
  line-height: 1.8;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.generated-at {
  margin-top: -12px;
  color: #94a3b8;
  font-size: 12px;
  text-align: right;
}

.section-block {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.section-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

.section-heading h2 {
  margin: 0;
  color: #1e293b;
  font-size: 18px;
  font-weight: 700;
}

.section-heading p {
  margin: 6px 0 0;
  color: #94a3b8;
  font-size: 13px;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.metric-card {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 10px;
  padding: 20px;
  border: 1px solid #e8edf5;
  border-radius: 12px;
  background: #fff;
}

.metric-label {
  color: #64748b;
  font-size: 13px;
}

.metric-value {
  color: #172033;
  font-size: 28px;
  font-weight: 700;
  line-height: 1.2;
  overflow-wrap: anywhere;
}

.metric-description {
  color: #94a3b8;
  font-size: 12px;
  line-height: 1.5;
}

.coverage-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.coverage-card {
  padding: 22px;
  border: 1px solid #e8edf5;
  border-radius: 12px;
  background: #fff;
}

.coverage-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 22px;
}

.coverage-top h3 {
  margin: 0;
  color: #334155;
  font-size: 15px;
}

.coverage-top p {
  margin: 7px 0 0;
  color: #94a3b8;
  font-size: 12px;
  line-height: 1.5;
}

.coverage-top strong {
  color: #2563eb;
  font-size: 25px;
  white-space: nowrap;
}

.coverage-detail {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 14px;
  color: #94a3b8;
  font-size: 12px;
}

.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.chart-card {
  min-width: 0;
  padding: 20px;
  border: 1px solid #e8edf5;
  border-radius: 12px;
  background: #fff;
}

.chart-heading {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 12px;
}

.chart-heading h3 {
  margin: 0;
  color: #334155;
  font-size: 15px;
}

.chart-heading span {
  color: #94a3b8;
  font-size: 12px;
  line-height: 1.5;
}

.chart-container {
  width: 100%;
  height: 300px;
}

.chart-container-medium {
  height: 330px;
}

.chart-container-tall {
  height: 380px;
}

.algorithm-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 24px;
  padding: 16px 20px;
  border: 1px solid #e8edf5;
  border-radius: 12px;
  background: #fff;
  color: #64748b;
  font-size: 12px;
}

.algorithm-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.empty-hint {
  max-width: 520px;
  margin: 0 auto;
  color: #94a3b8;
  font-size: 13px;
  line-height: 1.7;
  text-align: center;
}

.statistics-note {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 15px 18px;
  border: 1px solid #e8edf5;
  border-radius: 10px;
  background: #f8fafc;
  color: #64748b;
  font-size: 12px;
  line-height: 1.8;
}

.statistics-note :deep(.el-icon) {
  margin-top: 2px;
  flex-shrink: 0;
  color: #64748b;
}

@media (max-width: 1100px) {
  .metric-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .algorithm-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .page-header {
    flex-direction: column;
    padding: 22px;
  }

  .header-actions {
    width: 100%;
    justify-content: space-between;
  }

  .coverage-grid,
  .chart-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .metric-grid,
  .algorithm-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .coverage-top {
    flex-direction: column;
  }

  .coverage-detail {
    flex-direction: column;
  }

  .generated-at {
    text-align: left;
  }
}

@media (max-width: 440px) {
  .metric-grid,
  .algorithm-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .metric-value {
    font-size: 24px;
  }
}
</style>
