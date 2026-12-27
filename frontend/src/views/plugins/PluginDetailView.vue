<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { getPublicPluginDetail } from '../../api/plugins'

import type {
  PublicPluginDetail,
  PublicCompatibilityClaim,
  PublicCompatibilityRelation,
  PublicConflictCandidate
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
    // 仅调用公开插件详情接口。
    // 兼容声明、人工关系、自动冲突候选均由该接口返回。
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

function openEvidence(url?: string | null) {
  if (!url) {
    return
  }

  window.open(url, '_blank', 'noopener,noreferrer')
}

function supportStatusLabel(status: string): string {
  const labels: Record<string, string> = {
    SUPPORTED: '支持',
    UNSUPPORTED: '不支持',
    UNKNOWN: '未知'
  }

  return labels[status] || status
}

function supportStatusType(
  status: string
): 'success' | 'danger' | 'warning' | 'info' {
  const types: Record<
    string,
    'success' | 'danger' | 'warning' | 'info'
  > = {
    SUPPORTED: 'success',
    UNSUPPORTED: 'danger',
    UNKNOWN: 'warning'
  }

  return types[status] || 'info'
}

function relationTypeLabel(type: string): string {
  const labels: Record<string, string> = {
    CONFLICT: '互斥关系',
    REQUIRES: '依赖关系'
  }

  return labels[type] || type
}

function relationTypeTag(
  type: string
): 'danger' | 'success' | 'info' {
  if (type === 'CONFLICT') {
    return 'danger'
  }

  if (type === 'REQUIRES') {
    return 'success'
  }

  return 'info'
}

function conflictTypeLabel(type: string): string {
  const labels: Record<string, string> = {
    EMPTY_INTERSECTION: '版本约束交集为空'
  }

  return labels[type] || type
}

function extractionTypeLabel(type: string): string {
  const labels: Record<string, string> = {
    REPRESENTATIVE_MUS: '代表性最小不可满足子集（MUS）'
  }

  return labels[type] || type
}

function formatDate(value?: string | null): string {
  if (!value) {
    return '暂无'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString()
}

function claimTitle(claim: PublicCompatibilityClaim): string {
  return `插件版本 ${claim.pluginVersion} / DSH ${claim.dshVersion}`
}

function relationTitle(
  relation: PublicCompatibilityRelation
): string {
  return `${relation.pluginAName} ${relation.pluginAVersion} ↔ ${relation.pluginBName} ${relation.pluginBVersion}`
}

function conflictTitle(
  candidate: PublicConflictCandidate
): string {
  return `冲突候选 #${candidate.id}`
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
      <!-- 插件基本信息 -->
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

      <!-- 插件说明 -->
      <section class="detail-section">
        <div class="section-heading">
          <h2>插件说明</h2>
        </div>

        <p class="description">
          {{ plugin.description || '暂无详细说明。' }}
        </p>
      </section>

      <!-- 有效版本和依赖声明 -->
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
              <el-tag type="success" effect="plain">
                ACTIVE
              </el-tag>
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
                label="标准化约束"
                min-width="180"
              >
                <template #default="{ row }">
                  {{ row.normalizedConstraint || '暂无' }}
                </template>
              </el-table-column>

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

      <!-- 宿主兼容声明 -->
      <section class="detail-section">
        <div class="section-heading">
          <div>
            <h2>宿主兼容声明</h2>
            <p>
              展示已经审核通过的公开兼容性声明，
              不代表系统对任意插件组合的运行时保证。
            </p>
          </div>

          <el-tag type="info" effect="plain">
            {{ plugin.compatibilityClaims.length }} 条
          </el-tag>
        </div>

        <el-empty
          v-if="plugin.compatibilityClaims.length === 0"
          :image-size="65"
          description="暂无已审核并公开的宿主兼容声明"
        />

        <div
          v-else
          class="record-list"
        >
          <article
            v-for="claim in plugin.compatibilityClaims"
            :key="claim.id"
            class="record-card"
          >
            <div class="record-card-header">
              <div>
                <strong>{{ claimTitle(claim) }}</strong>
                <span class="record-id">声明 #{{ claim.id }}</span>
              </div>

              <el-tag
                :type="supportStatusType(claim.supportStatus)"
                effect="plain"
              >
                {{ supportStatusLabel(claim.supportStatus) }}
              </el-tag>
            </div>

            <div class="record-meta">
              <span>插件版本：{{ claim.pluginVersion }}</span>
              <span>宿主版本：{{ claim.dshVersion }}</span>
              <span>审核时间：{{ formatDate(claim.reviewedAt) }}</span>
            </div>

            <div
              v-if="claim.evidenceUrl"
              class="evidence-row"
            >
              <el-link
                type="primary"
                :underline="false"
                @click="openEvidence(claim.evidenceUrl)"
              >
                查看兼容性证据
                <el-icon><Link /></el-icon>
              </el-link>
            </div>

            <div v-else class="evidence-placeholder">
              暂无公开证据链接
            </div>
          </article>
        </div>
      </section>

      <!-- 人工互斥和依赖关系 -->
      <section class="detail-section">
        <div class="section-heading">
          <div>
            <h2>人工插件关系</h2>
            <p>
              展示已经审核通过且双方插件均处于公开有效状态的人工关系。
            </p>
          </div>

          <el-tag type="info" effect="plain">
            {{ plugin.relations.length }} 条
          </el-tag>
        </div>

        <el-empty
          v-if="plugin.relations.length === 0"
          :image-size="65"
          description="暂无已审核并公开的人工互斥或依赖关系"
        />

        <div
          v-else
          class="record-list"
        >
          <article
            v-for="relation in plugin.relations"
            :key="relation.id"
            class="record-card"
          >
            <div class="record-card-header">
              <div class="relation-title">
                <strong>{{ relationTitle(relation) }}</strong>
                <span class="record-id">关系 #{{ relation.id }}</span>
              </div>

              <el-tag
                :type="relationTypeTag(relation.relationType)"
                effect="plain"
              >
                {{ relationTypeLabel(relation.relationType) }}
              </el-tag>
            </div>

            <div class="relation-pair">
              <div class="relation-plugin">
                <span class="relation-plugin-name">
                  {{ relation.pluginAName }}
                </span>
                <span>版本 {{ relation.pluginAVersion }}</span>
                <span class="relation-plugin-id">
                  版本 ID：{{ relation.pluginVersionAId }}
                </span>
              </div>

              <div class="relation-symbol">
                {{ relation.relationType === 'CONFLICT' ? '≠' : '→' }}
              </div>

              <div class="relation-plugin">
                <span class="relation-plugin-name">
                  {{ relation.pluginBName }}
                </span>
                <span>版本 {{ relation.pluginBVersion }}</span>
                <span class="relation-plugin-id">
                  版本 ID：{{ relation.pluginVersionBId }}
                </span>
              </div>
            </div>

            <p
              v-if="relation.description"
              class="record-description"
            >
              {{ relation.description }}
            </p>

            <div class="record-meta">
              <span>
                审核时间：{{ formatDate(relation.reviewedAt) }}
              </span>
            </div>

            <div
              v-if="relation.evidenceUrl"
              class="evidence-row"
            >
              <el-link
                type="primary"
                :underline="false"
                @click="openEvidence(relation.evidenceUrl)"
              >
                查看关系证据
                <el-icon><Link /></el-icon>
              </el-link>
            </div>

            <div v-else class="evidence-placeholder">
              暂无公开证据链接
            </div>
          </article>
        </div>
      </section>

      <!-- 自动冲突候选 -->
      <section class="detail-section">
        <div class="section-heading">
          <div>
            <h2>自动发现的冲突候选</h2>
            <p>
              展示已审核且满足公开条件的自动约束冲突候选及其成员。
            </p>
          </div>

          <el-tag type="info" effect="plain">
            {{ plugin.conflictCandidates.length }} 条
          </el-tag>
        </div>

        <el-empty
          v-if="plugin.conflictCandidates.length === 0"
          :image-size="65"
          description="暂无已审核并公开的自动冲突候选"
        />

        <div
          v-else
          class="record-list"
        >
          <article
            v-for="candidate in plugin.conflictCandidates"
            :key="candidate.id"
            class="record-card conflict-card"
          >
            <div class="record-card-header">
              <div>
                <strong>{{ conflictTitle(candidate) }}</strong>
                <span class="record-id">
                  发现时间：{{ formatDate(candidate.createdAt) }}
                </span>
              </div>

              <el-tag type="danger" effect="plain">
                {{ conflictTypeLabel(candidate.conflictType) }}
              </el-tag>
            </div>

            <div class="conflict-summary">
              <div class="summary-item">
                <span class="summary-label">依赖模块</span>
                <strong>{{ candidate.dependencyName }}</strong>
              </div>

              <div class="summary-item">
                <span class="summary-label">成员数量</span>
                <strong>
                  {{ candidate.memberCount }}
                </strong>
              </div>

              <div class="summary-item">
                <span class="summary-label">实际展示成员</span>
                <strong>
                  {{ candidate.members.length }}
                </strong>
              </div>
            </div>

            <div class="extraction-info">
              提取方式：
              {{ extractionTypeLabel(candidate.extractionType) }}
            </div>

            <div class="member-section">
              <h3>冲突候选成员及约束</h3>

              <el-table
                v-if="candidate.members.length > 0"
                :data="candidate.members"
                stripe
                size="small"
                row-key="pluginVersionId"
              >
                <el-table-column
                  prop="pluginName"
                  label="插件名称"
                  min-width="150"
                />

                <el-table-column
                  prop="pluginVersion"
                  label="插件版本"
                  width="120"
                />

                <el-table-column
                  prop="dependencyName"
                  label="依赖模块"
                  min-width="140"
                />

                <el-table-column
                  prop="rawConstraintSnapshot"
                  label="原始约束"
                  min-width="180"
                />

                <el-table-column
                  label="标准化约束"
                  min-width="180"
                >
                  <template #default="{ row }">
                    {{ row.normalizedSnapshot || '暂无' }}
                  </template>
                </el-table-column>
              </el-table>

              <el-empty
                v-else
                :image-size="45"
                description="该冲突候选暂无可展示成员"
              />
            </div>
          </article>
        </div>
      </section>

      <!-- 结论说明 -->
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="公开信息与组合检查结论的区别"
      >
        本页展示已审核的兼容声明、人工插件关系和自动发现的冲突候选。
        依赖声明和单项兼容声明不等于任意插件组合的运行时兼容结论。
        实际组合是否满足宿主兼容性及依赖约束，应以系统组合检查结果为准。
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
  gap: 15px;
  margin-bottom: 18px;
}

.section-heading h2 {
  margin: 0 0 8px;
  font-size: 18px;
}

.section-heading p {
  margin: 0;
  color: var(--text-secondary);
  font-size: 12px;
  line-height: 1.7;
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

.dependency-section,
.member-section {
  margin-top: 18px;
}

.dependency-section h3,
.member-section h3 {
  margin: 0 0 12px;
  font-size: 14px;
}

.record-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.record-card {
  padding: 18px;
  border: 1px solid var(--border-color);
  border-radius: 9px;
  background: #fff;
}

.record-card-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  flex-wrap: wrap;
  gap: 12px;
}

.record-card-header > div:first-child {
  display: flex;
  flex-direction: column;
  gap: 7px;
  min-width: 0;
}

.record-card-header strong {
  font-size: 14px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.record-id {
  color: var(--text-secondary);
  font-size: 12px;
}

.record-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 22px;
  margin-top: 14px;
  color: var(--text-secondary);
  font-size: 12px;
}

.evidence-row {
  margin-top: 12px;
}

.evidence-placeholder {
  margin-top: 12px;
  color: var(--text-secondary);
  font-size: 12px;
}

.relation-pair {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 42px minmax(0, 1fr);
  align-items: center;
  gap: 12px;
  margin-top: 18px;
}

.relation-plugin {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding: 14px;
  min-width: 0;
  background: var(--el-fill-color-light, #f5f7fa);
  border-radius: 7px;
  color: #59677a;
  font-size: 12px;
  overflow-wrap: anywhere;
}

.relation-plugin-name {
  color: var(--el-text-color-primary, #303133);
  font-size: 14px;
  font-weight: 600;
}

.relation-plugin-id {
  color: var(--text-secondary);
  font-size: 11px;
}

.relation-symbol {
  text-align: center;
  font-size: 24px;
  font-weight: 600;
  color: var(--text-secondary);
}

.record-description {
  margin: 14px 0 0;
  color: #59677a;
  font-size: 13px;
  line-height: 1.8;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.conflict-card {
  border-left: 3px solid var(--el-color-danger-light-5, #fab6b6);
}

.conflict-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-top: 18px;
}

.summary-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 13px;
  background: var(--el-fill-color-light, #f5f7fa);
  border-radius: 7px;
  min-width: 0;
}

.summary-label {
  color: var(--text-secondary);
  font-size: 12px;
}

.summary-item strong {
  font-size: 14px;
  overflow-wrap: anywhere;
}

.extraction-info {
  margin-top: 14px;
  color: var(--text-secondary);
  font-size: 12px;
  line-height: 1.7;
}

.member-section {
  padding-top: 16px;
  border-top: 1px solid var(--border-color);
}

@media (max-width: 650px) {
  .detail-header {
    flex-direction: column;
  }

  .detail-header,
  .detail-section {
    padding: 17px;
  }

  .record-card {
    padding: 14px;
  }

  .relation-pair {
    grid-template-columns: minmax(0, 1fr);
    gap: 8px;
  }

  .relation-symbol {
    font-size: 18px;
    transform: rotate(90deg);
  }

  .conflict-summary {
    grid-template-columns: 1fr;
  }

  .section-heading {
    align-items: flex-start;
  }
}
</style>
