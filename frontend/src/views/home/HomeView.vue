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
import type { ECharts } from 'echarts'

import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import {
  getAdminStatistics,
  getPublicDshVersions,
  getPublicStatistics
} from '../../api/dashboard'

import { useAuthStore } from '../../stores/auth'

import type {
  AdminStatistics,
  PublicStatistics,
  DshVersion
} from '../../types/api'

const router = useRouter()
const authStore = useAuthStore()

const loading = ref(false)

const statistics = ref<AdminStatistics | PublicStatistics | null>(null)

const dshVersions = ref<DshVersion[]>([])

const statisticsAvailable = computed(
  () => statistics.value !== null
)

const statisticsSourceLabel = computed(
  () => authStore.isAuthenticated
    ? '管理员统计数据'
    : '公开统计数据'
)

const statisticsEmptyDescription = computed(
  () => authStore.isAuthenticated
    ? '当前账号没有可读取的管理员统计数据。'
    : '公开统计数据暂时不可用，请稍后重试。'
)

const chartElement = ref<HTMLDivElement | null>(null)

let chart: ECharts | null = null

const statisticItems = computed(() => {
  const data = statistics.value

  if (!data) {
    return []
  }

  // 管理员统计包含完整的七项指标。
  if ('totalPlugins' in data) {
    return [
      {
        label: '插件总数',
        value: data.totalPlugins
      },
      {
        label: '已发布插件',
        value: data.publishedPlugins
      },
      {
        label: '有效插件版本',
        value: data.activePluginVersions
      },
      {
        label: '待审核任务',
        value: data.pendingReviewTasks
      },
      {
        label: '已审核兼容声明',
        value: data.verifiedCompatibilityClaims
      },
      {
        label: '有效人工关系',
        value: data.effectiveManualRelations
      },
      {
        label: '检测历史',
        value: data.totalCheckRecords
      }
    ]
  }

  // 未登录用户只展示后端公开接口允许读取的四项指标。
  return [
    {
      label: '已发布插件',
      value: data.publishedPlugins
    },
    {
      label: '有效插件版本',
      value: data.activePluginVersions
    },
    {
      label: '已审核兼容声明',
      value: data.verifiedCompatibilityClaims
    },
    {
      label: '有效人工关系',
      value: data.effectiveManualRelations
    }
  ]
})

async function loadHomeData() {
  loading.value = true

  try {
    const tasks: Promise<unknown>[] = [
      getPublicDshVersions().then(result => {
        dshVersions.value = result
      })
    ]

    // 根据登录状态选择统计接口：
    // 访客只请求公开统计接口，不请求管理员统计接口。
    if (authStore.isAuthenticated) {
      tasks.push(
        getAdminStatistics()
          .then(result => {
            statistics.value = result
          })
          .catch(() => {
            statistics.value = null
          })
      )
    } else {
      tasks.push(
        getPublicStatistics()
          .then(result => {
            statistics.value = result
          })
          .catch(() => {
            statistics.value = null
          })
      )
    }

    await Promise.all(tasks)

    await nextTick()

    renderChart()
  } catch (error) {
    ElMessage.error(
      error instanceof Error
        ? error.message
        : '首页数据加载失败'
    )
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (
    !chartElement.value ||
    !statistics.value ||
    statisticItems.value.length === 0
  ) {
    chart?.dispose()
    chart = null
    return
  }

  if (!chart) {
    chart = echarts.init(chartElement.value)
  }

  const items = statisticItems.value

  chart.setOption({
    tooltip: {
      trigger: 'axis'
    },

    grid: {
      left: 110,
      right: 35,
      top: 20,
      bottom: 20
    },

    xAxis: {
      type: 'value',
      minInterval: 1
    },

    yAxis: {
      type: 'category',
      data: items.map(item => item.label)
    },

    series: [
      {
        name: '统计数量',
        type: 'bar',
        barWidth: 18,
        data: items.map(item => item.value),
        itemStyle: {
          borderRadius: [0, 5, 5, 0]
        },
        label: {
          show: true,
          position: 'right'
        }
      }
    ]
  })
}

function handleResize() {
  chart?.resize()
}

function go(path: string) {
  router.push(path)
}

watch(
  statistics,
  async () => {
    await nextTick()
    renderChart()
  }
)

onMounted(() => {
  window.addEventListener('resize', handleResize)
  loadHomeData()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div
    class="home-page"
    v-loading="loading"
  >
    <section class="hero-section">
      <div class="hero-content">
        <div class="hero-tag">
          DSH PLUGIN RISK DETECTION
        </div>

        <h1>
          插件安装组合风险检测系统
        </h1>

        <p>
          基于多插件依赖版本约束建模，
          利用 CSP 可满足性分析和 MUS 冲突提取，
          识别插件组合中的潜在约束冲突。
        </p>

        <div class="hero-actions">
          <el-button
            type="primary"
            size="large"
            @click="go('/compatibility/check')"
          >
            <el-icon><Search /></el-icon>
            开始组合检查
          </el-button>

          <el-button
            size="large"
            @click="go('/plugins')"
          >
            插件检索
          </el-button>
        </div>
      </div>

      <div class="hero-decoration">
        <div class="circle circle-one"></div>
        <div class="circle circle-two"></div>

        <div class="hero-symbol">
          <el-icon :size="76">
            <Connection />
          </el-icon>
          <span>CSP / MUS</span>
        </div>
      </div>
    </section>

    <section class="section-block">
      <div class="section-heading">
        <div>
          <h2>生态统计概览</h2>
          <p>统计数据以服务端实际返回结果为准</p>
        </div>

        <el-tag
          v-if="statisticsAvailable"
          type="success"
        >
          {{ statisticsSourceLabel }}
        </el-tag>
      </div>

      <template v-if="statisticsAvailable">
        <div class="statistics-grid">
          <div
            v-for="item in statisticItems"
            :key="item.label"
            class="statistics-card"
          >
            <span>{{ item.label }}</span>
            <strong>{{ item.value.toLocaleString() }}</strong>
          </div>
        </div>

        <div class="chart-card">
          <h3>生态数据分布</h3>
          <div
            ref="chartElement"
            class="statistics-chart"
          ></div>
        </div>
      </template>

      <el-empty
        v-else
        :description="statisticsEmptyDescription"
      >
        <el-button
          v-if="!authStore.isAuthenticated"
          type="primary"
          @click="go('/login')"
        >
          登录
        </el-button>
      </el-empty>
    </section>

    <section class="section-block">
      <div class="section-heading">
        <div>
          <h2>系统功能</h2>
          <p>围绕插件数据、依赖约束和组合风险开展检测</p>
        </div>
      </div>

      <div class="feature-grid">
        <div
          class="feature-card"
          @click="go('/plugins')"
        >
          <el-icon :size="30"><Grid /></el-icon>
          <h3>插件检索</h3>
          <p>查询插件信息、版本及依赖声明。</p>
        </div>

        <div
          class="feature-card"
          @click="go('/compatibility/check')"
        >
          <el-icon :size="30"><Connection /></el-icon>
          <h3>组合检查</h3>
          <p>选择宿主版本和插件版本，提交组合检测。</p>
        </div>

        <div
          class="feature-card"
          @click="go('/history')"
        >
          <el-icon :size="30"><Clock /></el-icon>
          <h3>检查历史</h3>
          <p>查询历史检查记录和报告。</p>
        </div>

        <div
          class="feature-card"
          @click="go('/publisher')"
        >
          <el-icon :size="30"><User /></el-icon>
          <h3>发布者工作台</h3>
          <p>维护插件版本、依赖和兼容性声明。</p>
        </div>
      </div>
    </section>

    <section class="section-block">
      <div class="section-heading">
        <div>
          <h2>宿主版本目录</h2>
          <p>数据来自后端公开宿主版本接口</p>
        </div>
      </div>

      <el-table
        :data="dshVersions"
        stripe
        empty-text="暂无公开宿主版本"
      >
        <el-table-column
          prop="version"
          label="宿主版本"
        />

        <el-table-column
          prop="channel"
          label="发布渠道"
        />

        <el-table-column
          prop="releaseDate"
          label="发布日期"
        />

        <el-table-column
          label="状态"
        >
          <template #default="{ row }">
            <el-tag type="success">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-alert
      title="检测范围说明"
      type="warning"
      :closable="false"
      show-icon
    >
      本系统基于已登记的插件元数据和依赖版本约束进行分析，
      不保证插件真实运行兼容。约束可满足不代表插件一定能够正常运行；
      声明层面的约束冲突也不等同于已经复现运行时故障。
    </el-alert>
  </div>
</template>