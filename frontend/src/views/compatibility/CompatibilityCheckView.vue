<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import {
  getActiveDshVersions,
  submitCombinationCheck
} from '../../api/compatibility'
import { searchPublicPlugins, getPublicPluginDetail } from '../../api/plugins'
import { ApiHttpError } from '../../api/http'
import { useAuthStore } from '../../stores/auth'
import { saveGuestCheckReport } from '../../utils/guest-check-report'

import type {
  CombinationCheckRequest,
  DshVersion,
  PublicPluginSummary,
  PublicPluginVersion
} from '../../types/api'

interface PluginChoice {
  summary: PublicPluginSummary
  versions: PublicPluginVersion[]
  expanded: boolean
  loading: boolean
  loaded: boolean
}

interface SelectedVersion {
  id: number
  pluginId: number
  pluginName: string
  version: string
  packageVersion?: string | null
}

const router = useRouter()
const authStore = useAuthStore()

const loading = ref(false)
const submitting = ref(false)
const hostLoading = ref(false)

const dshVersions = ref<DshVersion[]>([])
const dshVersionId = ref<number | undefined>()

const keyword = ref('')
const currentPage = ref(1)
const pageSize = 10
const total = ref(0)

const pluginChoices = ref<PluginChoice[]>([])
const selectedVersions = ref<SelectedVersion[]>([])

const errorMessage = ref('')

const selectedCount = computed(() => selectedVersions.value.length)

const isGuest = computed(() => !authStore.isAuthenticated)

async function loadDshVersions() {
  hostLoading.value = true

  try {
    dshVersions.value = await getActiveDshVersions()

    const firstHostVersion = dshVersions.value[0]

    if (!dshVersionId.value && firstHostVersion) {
      dshVersionId.value = firstHostVersion.id
    }
  } catch (error) {
    ElMessage.error(
      error instanceof Error
        ? error.message
        : '宿主版本加载失败'
    )
  } finally {
    hostLoading.value = false
  }
}

async function loadPlugins() {
  loading.value = true
  errorMessage.value = ''

  try {
    const result = await searchPublicPlugins({
      keyword: keyword.value.trim() || undefined,
      page: currentPage.value - 1,
      size: pageSize
    })

    pluginChoices.value = result.content.map(summary => ({
      summary,
      versions: [],
      expanded: false,
      loading: false,
      loaded: false
    }))

    total.value = result.totalElements
  } catch (error) {
    errorMessage.value = error instanceof Error
      ? error.message
      : '插件目录加载失败'
  } finally {
    loading.value = false
  }
}

async function togglePlugin(choice: PluginChoice) {
  choice.expanded = !choice.expanded

  if (!choice.expanded || choice.loaded || choice.loading) {
    return
  }

  choice.loading = true

  try {
    const detail = await getPublicPluginDetail(choice.summary.id)
    choice.versions = detail.versions || []
    choice.loaded = true
  } catch (error) {
    choice.expanded = false
    ElMessage.error(
      error instanceof Error
        ? error.message
        : '插件版本加载失败'
    )
  } finally {
    choice.loading = false
  }
}

function isVersionSelected(versionId: number): boolean {
  return selectedVersions.value.some(item => item.id === versionId)
}

function toggleVersion(
  choice: PluginChoice,
  version: PublicPluginVersion,
  checked: string | number | boolean
) {
  const selected = Boolean(checked)

  if (selected) {
    if (isVersionSelected(version.id)) {
      return
    }

    if (selectedVersions.value.length >= 20) {
      ElMessage.warning('一次最多选择 20 个插件版本')
      return
    }

    selectedVersions.value.push({
      id: version.id,
      pluginId: choice.summary.id,
      pluginName: choice.summary.name,
      version: version.version,
      packageVersion: version.packageVersion
    })
  } else {
    selectedVersions.value = selectedVersions.value.filter(
      item => item.id !== version.id
    )
  }
}

function removeSelected(versionId: number) {
  selectedVersions.value = selectedVersions.value.filter(
    item => item.id !== versionId
  )
}

function handleSearch() {
  currentPage.value = 1
  loadPlugins()
}

function handlePageChange(page: number) {
  currentPage.value = page
  loadPlugins()
}

function handleRequestError(error: unknown) {
  if (error instanceof ApiHttpError) {
    if (error.status === 401) {
      errorMessage.value = '登录状态已失效，请重新登录后再试。当前请求未降级为匿名请求。'
      return
    }

    if (error.status === 429) {
      errorMessage.value = '匿名检查请求过于频繁，已触发服务端限流，请稍后再试。'
      return
    }

    if (error.status === 403) {
      errorMessage.value = '当前账号没有执行组合检查的权限。'
      return
    }

    errorMessage.value = error.message
    return
  }

  errorMessage.value = error instanceof Error
    ? error.message
    : '组合检查失败，请稍后重试'
}

async function submitCheck() {
  errorMessage.value = ''

  if (!dshVersionId.value) {
    ElMessage.warning('请先选择 DSH 宿主版本')
    return
  }

  if (selectedVersions.value.length === 0) {
    ElMessage.warning('请至少选择一个插件版本')
    return
  }

  if (selectedVersions.value.length > 20) {
    ElMessage.warning('一次最多选择 20 个插件版本')
    return
  }

  const selectedHost = dshVersions.value.find(
    item => item.id === dshVersionId.value
  )

  if (!selectedHost) {
    ElMessage.warning('所选宿主版本已不可用，请重新选择')
    return
  }

  const request: CombinationCheckRequest = {
    dshVersionId: dshVersionId.value,
    pluginVersionIds: selectedVersions.value.map(item => item.id)
  }

  submitting.value = true

  try {
    const result = await submitCombinationCheck(request)

    if (result.recordId === null) {
      // 访客：仅在当前标签页保存本次结果，不请求历史或记录详情接口。
      saveGuestCheckReport({
        kind: 'GUEST_CHECK_REPORT',
        createdAt: new Date().toISOString(),
        hostVersion: selectedHost.version,
        request,
        selectedPlugins: selectedVersions.value.map(item => ({
          id: item.id,
          pluginId: item.pluginId,
          pluginName: item.pluginName,
          version: item.version,
          packageVersion: item.packageVersion
        })),
        result: {
          ...result,
          recordId: null
        }
      })

      ElMessage.success('检查完成。访客结果仅暂存在当前浏览器会话中，不会保存为检查历史。')

      await router.push({
        name: 'GuestCheckReport'
      })

      return
    }

    // 登录用户：保持原有持久化报告行为。
    ElMessage.success('组合检查完成，检查记录已保存')

    await router.push({
      name: 'CheckReport',
      params: {
        id: result.recordId
      },
      query: {
        algorithmStatus: result.algorithmStatus,
        hostCompatibility: result.hostCompatibility
      }
    })
  } catch (error) {
    handleRequestError(error)
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadDshVersions()
  loadPlugins()
})
</script>

<template>
  <div class="check-page">
    <section class="page-heading">
      <div>
        <h1>插件组合兼容性检查</h1>
        <p>
          选择一个 DSH 宿主版本和多个已发布插件的有效版本，
          执行正式组合约束检查。
        </p>
      </div>

      <el-tag
        v-if="isGuest"
        type="info"
        effect="plain"
      >
        访客模式 · 无需登录
      </el-tag>
      <el-tag
        v-else
        type="success"
        effect="plain"
      >
        登录模式 · 保存检查历史
      </el-tag>
    </section>

    <el-alert
      v-if="isGuest"
      type="info"
      :closable="false"
      show-icon
      title="访客可以直接执行组合检查。检查结果仅在当前浏览器标签页临时展示，不会保存到检查历史。"
    />

    <el-card shadow="never" class="selection-card">
      <template #header>
        <div class="card-header">
          <strong>第一步：选择 DSH 宿主版本</strong>
          <el-tag type="success" effect="plain">仅 ACTIVE 版本</el-tag>
        </div>
      </template>

      <el-select
        v-model="dshVersionId"
        v-loading="hostLoading"
        filterable
        placeholder="请选择宿主版本"
        class="host-select"
        size="large"
      >
        <el-option
          v-for="version in dshVersions"
          :key="version.id"
          :label="`${version.version} · ${version.channel}`"
          :value="version.id"
        />
      </el-select>

      <el-empty
        v-if="!hostLoading && dshVersions.length === 0"
        description="当前没有可用的 ACTIVE 宿主版本"
      />
    </el-card>

    <el-card shadow="never" class="selection-card">
      <template #header>
        <div class="card-header">
          <strong>第二步：选择插件版本</strong>
          <el-tag
            :type="selectedCount >= 20 ? 'warning' : 'info'"
            effect="plain"
          >
            已选择 {{ selectedCount }} / 20
          </el-tag>
        </div>
      </template>

      <el-input
        v-model="keyword"
        clearable
        placeholder="搜索已发布插件名称"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      >
        <template #append>
          <el-button @click="handleSearch">
            <el-icon><Search /></el-icon>
            搜索
          </el-button>
        </template>
      </el-input>

      <el-alert
        class="selection-tip"
        type="info"
        :closable="false"
        show-icon
      >
        展开插件后选择其 ACTIVE 版本。只有已发布插件及有效版本可以参与正式检测。
      </el-alert>

      <div v-loading="loading" class="plugin-choices">
        <article
          v-for="choice in pluginChoices"
          :key="choice.summary.id"
          class="plugin-choice"
        >
          <div class="plugin-choice-header">
            <div class="plugin-info">
              <strong>{{ choice.summary.name }}</strong>
              <span>{{ choice.summary.packageName || '未提供包名' }}</span>
              <p>{{ choice.summary.summary || '暂无简介' }}</p>
            </div>

            <el-button
              :loading="choice.loading"
              @click="togglePlugin(choice)"
            >
              {{ choice.expanded ? '收起版本' : '选择版本' }}
              <el-icon>
                <ArrowDown v-if="!choice.expanded" />
                <ArrowUp v-else />
              </el-icon>
            </el-button>
          </div>

          <div
            v-if="choice.expanded"
            class="version-list"
          >
            <el-empty
              v-if="choice.loaded && choice.versions.length === 0"
              description="该插件暂无 ACTIVE 版本"
              :image-size="60"
            />

            <div
              v-for="version in choice.versions"
              :key="version.id"
              class="version-option"
            >
              <el-checkbox
                :model-value="isVersionSelected(version.id)"
                :disabled="
                  !isVersionSelected(version.id) &&
                  selectedCount >= 20
                "
                @change="toggleVersion(choice, version, $event)"
              >
                <span class="version-name">
                  {{ version.version }}
                </span>
                <span class="version-package">
                  {{ version.packageVersion || '未提供包版本' }}
                </span>
              </el-checkbox>

              <span class="version-id">ID: {{ version.id }}</span>
            </div>
          </div>
        </article>

        <el-empty
          v-if="!loading && pluginChoices.length === 0"
          description="没有找到符合条件的已发布插件"
        />
      </div>

      <div
        v-if="total > pageSize"
        class="pagination"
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
    </el-card>

    <el-card shadow="never" class="selection-card">
      <template #header>
        <div class="card-header">
          <strong>第三步：确认检查集合</strong>
          <span class="muted-text">
            {{ selectedCount }} 个插件版本
          </span>
        </div>
      </template>

      <el-empty
        v-if="selectedVersions.length === 0"
        description="尚未选择插件版本"
        :image-size="70"
      />

      <div v-else class="selected-list">
        <el-tag
          v-for="item in selectedVersions"
          :key="item.id"
          closable
          size="large"
          @close="removeSelected(item.id)"
        >
          {{ item.pluginName }} · {{ item.version }}（ID {{ item.id }}）
        </el-tag>
      </div>

      <el-alert
        v-if="errorMessage"
        class="error-alert"
        type="error"
        :closable="false"
        show-icon
        :title="errorMessage"
      />

      <div class="submit-row">
        <span class="muted-text">
          {{
            isGuest
              ? '访客结果仅临时展示，不写入检查历史。'
              : '本次检查结果将保存为一条检查记录。'
          }}
        </span>

        <el-button
          type="primary"
          size="large"
          :loading="submitting"
          :disabled="!dshVersionId || selectedCount === 0"
          @click="submitCheck"
        >
          <el-icon><Cpu /></el-icon>
          提交组合检查
        </el-button>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.check-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.page-heading {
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

.selection-card {
  border-radius: 10px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.host-select {
  width: min(100%, 480px);
}

.selection-tip {
  margin: 16px 0;
}

.plugin-choices {
  min-height: 100px;
}

.plugin-choice {
  padding: 17px 4px;
  border-bottom: 1px solid var(--border-color);
}

.plugin-choice-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

.plugin-info {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.plugin-info strong {
  font-size: 15px;
}

.plugin-info span,
.plugin-info p,
.muted-text {
  color: var(--text-secondary);
  font-size: 12px;
}

.plugin-info p {
  margin: 0;
  line-height: 1.6;
}

.version-list {
  margin: 15px 0 0 12px;
  padding: 12px 15px;
  border-radius: 8px;
  background: #f7f9fc;
}

.version-option {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 9px 0;
  border-bottom: 1px solid #e8edf4;
}

.version-option:last-child {
  border-bottom: 0;
}

.version-name {
  font-weight: 600;
}

.version-package,
.version-id {
  margin-left: 12px;
  color: var(--text-secondary);
  font-size: 12px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}

.selected-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.submit-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-top: 22px;
}

.error-alert {
  margin-top: 18px;
}

@media (max-width: 650px) {
  .page-heading,
  .plugin-choice-header,
  .submit-row {
    align-items: flex-start;
    flex-direction: column;
  }

  .version-option {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }
}
</style>