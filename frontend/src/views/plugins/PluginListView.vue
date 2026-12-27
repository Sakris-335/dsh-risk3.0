<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import {
  getPublicStatistics,
  searchPublicPlugins
} from '../../api/plugins'

import type {
  PublicPluginSummary,
  PublicStatistics
} from '../../types/api'

const router = useRouter()

const loading = ref(false)
const statisticsLoading = ref(false)

// 检索条件
const keyword = ref('')
const name = ref('')
const authorPrefix = ref('')
const packageName = ref('')
const repoUrl = ref('')

// 分页
const currentPage = ref(1)
const pageSize = 10
const total = ref(0)

// 页面数据
const plugins = ref<PublicPluginSummary[]>([])
const statistics = ref<PublicStatistics | null>(null)

// 统一清理检索条件，空字符串不提交给后端
function normalizeSearchValue(value: string): string | undefined {
  const normalized = value.trim()
  return normalized || undefined
}

// 加载公开插件
async function loadPlugins() {
  loading.value = true

  try {
    const result = await searchPublicPlugins({
      keyword: normalizeSearchValue(keyword.value),
      name: normalizeSearchValue(name.value),
      authorPrefix: normalizeSearchValue(authorPrefix.value),
      packageName: normalizeSearchValue(packageName.value),
      repoUrl: normalizeSearchValue(repoUrl.value),
      page: currentPage.value - 1,
      size: pageSize
    })

    plugins.value = result.content
    total.value = result.totalElements
  } catch (error) {
    ElMessage.error(
      error instanceof Error
        ? error.message
        : '插件目录加载失败'
    )
  } finally {
    loading.value = false
  }
}

// 加载公开统计
async function loadStatistics() {
  statisticsLoading.value = true

  try {
    statistics.value = await getPublicStatistics()
  } catch {
    statistics.value = null
  } finally {
    statisticsLoading.value = false
  }
}

// 提交检索
function handleSearch() {
  currentPage.value = 1
  loadPlugins()
}

// 重置检索条件
function handleReset() {
  keyword.value = ''
  name.value = ''
  authorPrefix.value = ''
  packageName.value = ''
  repoUrl.value = ''

  currentPage.value = 1
  loadPlugins()
}

// 切换分页
function handlePageChange(page: number) {
  currentPage.value = page
  loadPlugins()
}

// 打开插件详情
function openDetail(plugin: PublicPluginSummary) {
  router.push({
    name: 'PluginDetail',
    params: {
      id: plugin.id
    }
  })
}

onMounted(() => {
  loadPlugins()
  loadStatistics()
})
</script>

<template>
  <div class="plugin-list-page">
    <section class="page-heading">
      <div>
        <h1>插件检索</h1>
        <p>
          浏览已正式发布的插件，查看有效版本和依赖约束声明。
        </p>
      </div>
    </section>

    <!-- 公开统计 -->
    <section
      v-loading="statisticsLoading"
      class="public-statistics"
    >
      <template v-if="statistics">
        <div class="stat-card">
          <span>已发布插件</span>
          <strong>
            {{ statistics.publishedPlugins.toLocaleString() }}
          </strong>
        </div>

        <div class="stat-card">
          <span>有效插件版本</span>
          <strong>
            {{ statistics.activePluginVersions.toLocaleString() }}
          </strong>
        </div>

        <div class="stat-card">
          <span>已审核兼容声明</span>
          <strong>
            {{ statistics.verifiedCompatibilityClaims.toLocaleString() }}
          </strong>
        </div>

        <div class="stat-card">
          <span>有效人工关系</span>
          <strong>
            {{ statistics.effectiveManualRelations.toLocaleString() }}
          </strong>
        </div>
      </template>

      <el-empty
        v-else
        :image-size="55"
        description="公开统计暂不可用"
      />
    </section>

    <!-- 多条件检索 -->
    <section class="plugin-search-panel">
      <div class="search-panel-heading">
        <h2>检索条件</h2>
        <span>支持多个条件组合查询</span>
      </div>

      <div class="search-fields">
        <div class="search-field search-field-keyword">
          <label for="plugin-keyword">关键词</label>
          <el-input
            id="plugin-keyword"
            v-model="keyword"
            clearable
            placeholder="名称、作者标识、包名或仓库地址"
            @keyup.enter="handleSearch"
          />
        </div>

        <div class="search-field">
          <label for="plugin-name">插件名称</label>
          <el-input
            id="plugin-name"
            v-model="name"
            clearable
            placeholder="输入插件名称"
            @keyup.enter="handleSearch"
          />
        </div>

        <div class="search-field">
          <label for="plugin-author-prefix">作者前缀</label>
          <el-input
            id="plugin-author-prefix"
            v-model="authorPrefix"
            clearable
            placeholder="输入作者标识"
            @keyup.enter="handleSearch"
          />
        </div>

        <div class="search-field">
          <label for="plugin-package-name">包名</label>
          <el-input
            id="plugin-package-name"
            v-model="packageName"
            clearable
            placeholder="输入插件包名"
            @keyup.enter="handleSearch"
          />
        </div>

        <div class="search-field">
          <label for="plugin-repo-url">仓库地址</label>
          <el-input
            id="plugin-repo-url"
            v-model="repoUrl"
            clearable
            placeholder="输入仓库地址或地址片段"
            @keyup.enter="handleSearch"
          />
        </div>
      </div>

      <div class="search-actions">
        <el-button
          type="primary"
          :loading="loading"
          @click="handleSearch"
        >
          <el-icon><Search /></el-icon>
          搜索
        </el-button>

        <el-button
          :disabled="loading"
          @click="handleReset"
        >
          <el-icon><RefreshLeft /></el-icon>
          重置
        </el-button>
      </div>

      <div class="result-summary">
        共找到 {{ total.toLocaleString() }} 个公开插件
      </div>

      <!-- 插件列表 -->
      <div
        v-loading="loading"
        class="plugin-list"
      >
        <article
          v-for="plugin in plugins"
          :key="plugin.id"
          class="plugin-card"
          @click="openDetail(plugin)"
        >
          <div class="plugin-card-main">
            <div class="plugin-title-row">
              <h3>{{ plugin.name }}</h3>
              <el-tag type="success" effect="plain">
                已发布
              </el-tag>
            </div>

            <div class="plugin-meta">
              <span v-if="plugin.authorPrefix">
                作者标识：{{ plugin.authorPrefix }}
              </span>

              <span v-if="plugin.packageName">
                包名：{{ plugin.packageName }}
              </span>
            </div>

            <p class="plugin-summary">
              {{ plugin.summary || '暂无插件简介' }}
            </p>

            <a
              :href="plugin.repoUrl"
              target="_blank"
              rel="noopener noreferrer"
              class="repo-link"
              @click.stop
            >
              查看项目仓库
            </a>
          </div>

          <div class="plugin-card-action">
            <el-button type="primary" plain>
              查看详情
              <el-icon><ArrowRight /></el-icon>
            </el-button>
          </div>
        </article>

        <el-empty
          v-if="!loading && plugins.length === 0"
          description="没有找到符合条件的公开插件"
        />
      </div>

      <!-- 分页 -->
      <div
        v-if="total > pageSize"
        class="pagination-container"
      >
        <el-pagination
          background
          layout="prev, pager, next, total"
          :current-page="currentPage"
          :page-size="pageSize"
          :total="total"
          @current-change="handlePageChange"
        />
      </div>
    </section>

    <!-- 公开目录范围说明 -->
    <el-alert
      class="catalog-notice"
      type="info"
      :closable="false"
      show-icon
      title="目录数据说明"
    >
      公开目录仅展示已发布插件及其有效版本，不展示待审核、草稿、
      已驳回或已下架插件。依赖声明是插件登记的元数据，
      解析状态为 UNKNOWN 不代表依赖兼容或冲突。
    </el-alert>
  </div>
</template>

<style scoped>
.plugin-list-page {
  display: flex;
  flex-direction: column;
  gap: 22px;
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

.public-statistics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  min-height: 100px;
}

.stat-card {
  padding: 19px 21px;
  border: 1px solid var(--border-color);
  border-radius: 10px;
  background: #fff;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.stat-card span {
  color: var(--text-secondary);
  font-size: 13px;
}

.stat-card strong {
  color: #263e65;
  font-size: 25px;
}

.plugin-search-panel {
  padding: 22px;
  background: #fff;
  border: 1px solid var(--border-color);
  border-radius: 10px;
}

.search-panel-heading {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 18px;
}

.search-panel-heading h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.search-panel-heading span {
  color: var(--text-secondary);
  font-size: 12px;
}

.search-fields {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.search-field {
  display: flex;
  flex-direction: column;
  gap: 7px;
  min-width: 0;
}

.search-field-keyword {
  grid-column: 1 / -1;
}

.search-field label {
  color: #59677a;
  font-size: 13px;
}

.search-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 18px;
}

.result-summary {
  margin: 18px 0 12px;
  color: var(--text-secondary);
  font-size: 13px;
}

.plugin-list {
  min-height: 180px;
}

.plugin-card {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 20px;
  padding: 20px 4px;
  border-bottom: 1px solid var(--border-color);
  cursor: pointer;
}

.plugin-card:hover h3 {
  color: var(--primary-color);
}

.plugin-card-main {
  min-width: 0;
}

.plugin-title-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.plugin-title-row h3 {
  margin: 0;
  font-size: 16px;
  transition: color .15s;
}

.plugin-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-top: 10px;
  color: var(--text-secondary);
  font-size: 12px;
}

.plugin-summary {
  margin: 12px 0;
  color: #59677a;
  font-size: 13px;
  line-height: 1.7;
}

.repo-link {
  color: var(--primary-color);
  font-size: 12px;
  text-decoration: none;
}

.plugin-card-action {
  flex-shrink: 0;
}

.pagination-container {
  display: flex;
  justify-content: flex-end;
  margin-top: 22px;
}

.catalog-notice {
  margin-bottom: 5px;
}

@media (max-width: 850px) {
  .public-statistics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .public-statistics {
    grid-template-columns: 1fr 1fr;
  }

  .search-fields {
    grid-template-columns: 1fr;
  }

  .search-field-keyword {
    grid-column: auto;
  }

  .search-panel-heading {
    align-items: flex-start;
    flex-direction: column;
    gap: 6px;
  }

  .plugin-card {
    align-items: flex-start;
    flex-direction: column;
  }

  .plugin-card-action {
    align-self: flex-end;
  }

  .plugin-search-panel {
    padding: 15px;
  }

  .search-actions {
    justify-content: flex-start;
  }
}
</style>
