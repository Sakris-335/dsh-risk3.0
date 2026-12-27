<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { getPublicPluginDetail } from '../../api/plugins'

import type {
  PublicPluginDetail
} from '../../types/api'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const plugin = ref<PublicPluginDetail | null>(null)

const pluginId = computed(() => Number(route.params.id))

async function loadDetail() {
  if (!Number.isInteger(pluginId.value) || pluginId.value <= 0) {
    ElMessage.error('插件ID无效')
    router.replace('/plugins')
    return
  }

  loading.value = true
  plugin.value = null

  try {
    plugin.value = await getPublicPluginDetail(pluginId.value)
  } catch (error) {
    ElMessage.error(
      error instanceof Error
        ? error.message
        : '插件详情加载失败'
    )

    router.replace('/plugins')
  } finally {
    loading.value = false
  }
}

function goBack() {
  router.push('/plugins')
}

function openRepository() {
  if (!plugin.value?.repoUrl) {
    return
  }

  window.open(
    plugin.value.repoUrl,
    '_blank',
    'noopener,noreferrer'
  )
}

watch(pluginId, loadDetail)

onMounted(loadDetail)
</script>

<template>
  <div
    v-loading="loading"
    class="plugin-detail-page"
  >
    <div class="detail-toolbar">
      <el-button text @click="goBack">
        <el-icon><ArrowLeft /></el-icon>
        返回插件目录
      </el-button>
    </div>

    <template v-if="plugin">
      <section class="detail-header">
        <div class="detail-title">
          <div class="title-line">
            <h1>{{ plugin.name }}</h1>
            <el-tag type="success">已发布</el-tag>
          </div>

          <p v-if="plugin.summary">
            {{ plugin.summary }}
          </p>

          <div class="detail-meta">
            <span v-if="plugin.authorPrefix">
              作者标识：{{ plugin.authorPrefix }}
            </span>
            <span v-if="plugin.packageName">
              包名：{{ plugin.packageName }}
            </span>
          </div>
        </div>

        <el-button type="primary" @click="openRepository">
          <el-icon><Link /></el-icon>
          项目仓库
        </el-button>
      </section>

      <section class="detail-section">
        <div class="section-heading">
          <h2>插件说明</h2>
        </div>
        <p class="description">
          {{ plugin.description || '暂无详细说明。' }}
        </p>
      </section>

      <section class="detail-section">
        <div class="section-heading">
          <div>
            <h2>有效版本</h2>
            <p>当前公开 {{ plugin.versions.length }} 个 ACTIVE 版本</p>
          </div>
        </div>

        <el-empty
          v-if="plugin.versions.length === 0"
          description="该插件当前没有公开的有效版本"
        />

        <div
          v-for="version in plugin.versions"
          :key="version.id"
          class="version-card"
        >
          <div class="version-header">
            <div>
              <strong>版本 {{ version.version }}</strong>
              <el-tag type="success" effect="plain">ACTIVE</el-tag>
            </div>
            <span v-if="version.releaseDate">
              发布日期：{{ version.releaseDate }}
            </span>
          </div>

          <div v-if="version.packageVersion" class="version-meta">
            包版本：{{ version.packageVersion }}
          </div>

          <p v-if="version.releaseNotes" class="release-notes">
            {{ version.releaseNotes }}
          </p>

          <a
            v-if="version.sourceUrl"
            :href="version.sourceUrl"
            target="_blank"
            rel="noopener noreferrer"
            class="source-link"
          >
            查看版本来源
          </a>

          <div class="dependency-section">
            <h3>依赖声明</h3>

            <el-table
              v-if="version.dependencies.length > 0"
              :data="version.dependencies"
              stripe
              size="small"
            >
              <el-table-column
                prop="dependencyName"
                label="依赖模块"
                min-width="150"
              />

              <el-table-column
                prop="rawConstraint"
                label="原始版本约束"
                min-width="200"
              />

              <el-table-column
                prop="parseStatus"
                label="解析状态"
                width="130"
              >
                <template #default="{ row }">
                  <el-tag
                    :type="row.parseStatus === 'PARSED' ? 'success' : 'warning'"
                    effect="plain"
                  >
                    {{ row.parseStatus }}
                  </el-tag>
                </template>
              </el-table-column>

              <el-table-column
                prop="parserVersion"
                label="解析器版本"
                width="130"
              />
            </el-table>

            <el-empty
              v-else
              :image-size="50"
              description="该版本暂无依赖声明"
            />
          </div>
        </div>
      </section>

      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="依赖声明不等于运行时兼容结论"
      >
        本页展示的是已登记的依赖版本约束。解析状态和原始约束仅用于说明元数据，
        是否满足组合约束需要通过系统组合检查接口进行判定。
      </el-alert>
    </template>
  </div>
</template>

<style scoped>
.plugin-detail-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.detail-toolbar {
  display: flex;
  justify-content: flex-start;
}

.detail-header,
.detail-section {
  padding: 24px;
  background: #fff;
  border: 1px solid var(--border-color);
  border-radius: 10px;
}

.detail-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 20px;
}

.title-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.title-line h1 {
  margin: 0;
  font-size: 24px;
}

.detail-title > p {
  color: #59677a;
  line-height: 1.8;
}

.detail-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 18px;
  color: var(--text-secondary);
  font-size: 12px;
}

.section-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.section-heading h2 {
  margin: 0 0 8px;
  font-size: 18px;
}

.section-heading p {
  margin: 0;
  color: var(--text-secondary);
  font-size: 12px;
}

.description {
  white-space: pre-wrap;
  color: #4e5d70;
  line-height: 1.9;
  font-size: 14px;
}

.version-card {
  margin-top: 18px;
  padding: 20px;
  border: 1px solid var(--border-color);
  border-radius: 9px;
}

.version-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.version-header > div {
  display: flex;
  align-items: center;
  gap: 10px;
}

.version-header strong {
  font-size: 16px;
}

.version-header > span,
.version-meta {
  color: var(--text-secondary);
  font-size: 12px;
}

.version-meta {
  margin-top: 12px;
}

.release-notes {
  color: #59677a;
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
}

.source-link {
  display: inline-block;
  margin: 5px 0 15px;
  color: var(--primary-color);
  font-size: 12px;
  text-decoration: none;
}

.dependency-section {
  margin-top: 18px;
}

.dependency-section h3 {
  margin: 0 0 12px;
  font-size: 14px;
}

@media (max-width: 650px) {
  .detail-header {
    flex-direction: column;
  }

  .detail-header,
  .detail-section {
    padding: 17px;
  }
}
</style>