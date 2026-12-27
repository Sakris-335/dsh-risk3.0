<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { ApiHttpError } from '../../api/http'
import {
  uploadMetadataFile,
  getMetadataImportBatches,
  getMetadataImportBatch,
  getMetadataImportDetails,
  downloadMetadataImportErrors
} from '../../api/admin-pipeline'

import type {
  MetadataImportBatch,
  MetadataImportBatchStatus,
  MetadataImportDetail,
  ImportDetailStatus,
  PageResponse
} from '../../types/api'

const selectedFile = ref<File | null>(null)
const uploading = ref(false)
const result = ref<MetadataImportBatch | null>(null)
const errorMessage = ref('')

// 批次历史
const historyLoading = ref(false)
const historyError = ref('')
const batchHistory = ref<PageResponse<MetadataImportBatch> | null>(null)
const historyPage = ref(0)
const historySize = ref(10)
const historyStatus = ref<MetadataImportBatchStatus | ''>('')

// 批次详情抽屉
const detailVisible = ref(false)
const batchDetailLoading = ref(false)
const selectedBatchId = ref<number | null>(null)
const batchDetail = ref<MetadataImportBatch | null>(null)

// 插件组明细分页
const detailLoading = ref(false)
const detailError = ref('')
const detailPage = ref(0)
const detailSize = ref(10)
const detailStatus = ref<ImportDetailStatus | ''>('')
const detailResult = ref<PageResponse<MetadataImportDetail> | null>(null)

// 当前下载中的批次和格式
const downloading = ref<string | null>(null)

const detailTitle = computed(() => {
  return selectedBatchId.value
    ? `导入批次详情 #${selectedBatchId.value}`
    : '导入批次详情'
})

function onFileChange(file: { raw?: File }) {
  const raw = file.raw
  if (!raw) return

  const lowerName = raw.name.toLowerCase()
  if (!lowerName.endsWith('.csv') && !lowerName.endsWith('.json')) {
    ElMessage.error('仅支持 CSV 或 JSON 文件')
    selectedFile.value = null
    return
  }

  if (raw.size > 10 * 1024 * 1024) {
    ElMessage.error('文件不能超过 10 MB')
    selectedFile.value = null
    return
  }

  selectedFile.value = raw
  result.value = null
  errorMessage.value = ''
}

function onFileRemove() {
  selectedFile.value = null
}

async function submitImport() {
  if (!selectedFile.value || uploading.value) return

  uploading.value = true
  errorMessage.value = ''

  try {
    result.value = await uploadMetadataFile(selectedFile.value)
    ElMessage.success('文件处理完成，已返回导入批次结果')

    // 上传成功后刷新历史，并自动回到第一页。
    historyPage.value = 0
    await loadBatchHistory()
  } catch (error) {
    errorMessage.value = error instanceof ApiHttpError
      ? error.message
      : '导入请求失败，请检查文件或后端服务'
  } finally {
    uploading.value = false
  }
}

async function loadBatchHistory() {
  if (historyLoading.value) return

  historyLoading.value = true
  historyError.value = ''

  try {
    batchHistory.value = await getMetadataImportBatches(
      historyPage.value,
      historySize.value,
      historyStatus.value || undefined
    )
  } catch (error) {
    historyError.value = error instanceof ApiHttpError
      ? error.message
      : '批次历史加载失败，请稍后重试'
  } finally {
    historyLoading.value = false
  }
}

function onHistoryPageChange(page: number) {
  historyPage.value = page - 1
  void loadBatchHistory()
}

function onHistorySizeChange(size: number) {
  historySize.value = size
  historyPage.value = 0
  void loadBatchHistory()
}

function onHistoryStatusChange() {
  historyPage.value = 0
  void loadBatchHistory()
}

async function openBatchDetails(batchId: number) {
  selectedBatchId.value = batchId
  detailVisible.value = true

  batchDetail.value = null
  detailResult.value = null
  detailError.value = ''
  detailPage.value = 0
  detailStatus.value = ''

  await Promise.all([
    loadBatchDetail(batchId),
    loadBatchDetailRows(batchId)
  ])
}

async function loadBatchDetail(batchId: number) {
  batchDetailLoading.value = true

  try {
    batchDetail.value = await getMetadataImportBatch(batchId)
  } catch (error) {
    ElMessage.error(
      error instanceof ApiHttpError
        ? error.message
        : '批次详情加载失败'
    )
  } finally {
    batchDetailLoading.value = false
  }
}

async function loadBatchDetailRows(batchId: number) {
  detailLoading.value = true
  detailError.value = ''

  try {
    detailResult.value = await getMetadataImportDetails(
      batchId,
      detailPage.value,
      detailSize.value,
      detailStatus.value || undefined
    )
  } catch (error) {
    detailError.value = error instanceof ApiHttpError
      ? error.message
      : '插件组明细加载失败，请稍后重试'
  } finally {
    detailLoading.value = false
  }
}

function reloadBatchDetailRows() {
  if (selectedBatchId.value === null) return
  void loadBatchDetailRows(selectedBatchId.value)
}

function onDetailPageChange(page: number) {
  detailPage.value = page - 1
  reloadBatchDetailRows()
}

function onDetailSizeChange(size: number) {
  detailSize.value = size
  detailPage.value = 0
  reloadBatchDetailRows()
}

function onDetailStatusChange() {
  detailPage.value = 0
  reloadBatchDetailRows()
}

async function exportErrors(format: 'csv' | 'json') {
  const batchId = selectedBatchId.value
  if (batchId === null || downloading.value !== null) return

  const downloadKey = `${batchId}-${format}`
  downloading.value = downloadKey

  try {
    const file = await downloadMetadataImportErrors(batchId, format)
    const objectUrl = URL.createObjectURL(file.blob)

    const anchor = document.createElement('a')
    anchor.href = objectUrl
    anchor.download = file.fileName
    anchor.style.display = 'none'

    document.body.appendChild(anchor)
    anchor.click()
    document.body.removeChild(anchor)

    window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1000)

    ElMessage.success(`失败明细已开始下载：${file.fileName}`)
  } catch (error) {
    ElMessage.error(
      error instanceof ApiHttpError
        ? error.message
        : '失败明细下载失败，请稍后重试'
    )
  } finally {
    downloading.value = null
  }
}

function statusLabel(status: string) {
  const labels: Record<string, string> = {
    PROCESSING: '处理中',
    COMPLETED: '全部完成',
    PARTIAL: '部分成功',
    FAILED: '失败',
    IMPORTED: '已导入',
    SKIPPED: '已跳过'
  }
  return labels[status] || status
}

function statusType(
  status: string
): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'COMPLETED' || status === 'IMPORTED') return 'success'
  if (status === 'PARTIAL' || status === 'SKIPPED') return 'warning'
  if (status === 'FAILED') return 'danger'
  return 'info'
}

function formatTime(value?: string | null) {
  return value ? new Date(value).toLocaleString() : '—'
}

function displayValue(value?: string | number | null) {
  if (value === null || value === undefined || value === '') return '—'
  return String(value)
}

onMounted(() => {
  void loadBatchHistory()
})
</script>

<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <h2>元数据导入</h2>
        <p>上传插件元数据文件，系统会逐插件组解析、校验和写入。</p>
      </div>
      <el-button
        :loading="historyLoading"
        @click="loadBatchHistory"
      >
        刷新批次历史
      </el-button>
    </div>

    <el-alert
      title="导入规则"
      type="info"
      :closable="false"
      show-icon
    >
      <template #default>
        支持 UTF-8 编码的 CSV、JSON 文件，单文件最大 10 MB。
        相同文件内容会命中 SHA-256 幂等检查，不会重复写入。
        已存在的插件组会被跳过，不覆盖历史数据。
      </template>
    </el-alert>

    <el-card class="section-card">
      <template #header>
        <strong>上传文件</strong>
      </template>

      <el-upload
        drag
        action=""
        :auto-upload="false"
        :show-file-list="true"
        :limit="1"
        accept=".csv,.json"
        :on-change="onFileChange"
        :on-remove="onFileRemove"
      >
        <el-icon class="upload-icon"><upload-filled /></el-icon>
        <div class="el-upload__text">
          将 CSV / JSON 文件拖到此处，或 <em>点击选择文件</em>
        </div>
        <template #tip>
          <div class="el-upload__tip">
            文件仅用于本次导入，不会由浏览器直接上传到第三方服务。
          </div>
        </template>
      </el-upload>

      <div class="actions">
        <el-button
          type="primary"
          :disabled="!selectedFile"
          :loading="uploading"
          @click="submitImport"
        >
          开始导入
        </el-button>
        <span v-if="selectedFile" class="muted">
          {{ selectedFile.name }} ·
          {{ (selectedFile.size / 1024).toFixed(1) }} KB
        </span>
      </div>

      <el-alert
        v-if="errorMessage"
        class="result-alert"
        type="error"
        :title="errorMessage"
        show-icon
        :closable="false"
      />
    </el-card>

    <el-card v-if="result" class="section-card">
      <template #header>
        <div class="card-header">
          <strong>本次导入结果</strong>
          <el-tag :type="statusType(result.status)">
            {{ statusLabel(result.status) }}
          </el-tag>
        </div>
      </template>

      <el-descriptions :column="2" border>
        <el-descriptions-item label="批次 ID">
          <strong>{{ result.batchId }}</strong>
        </el-descriptions-item>
        <el-descriptions-item label="文件名">
          {{ result.fileName }}
        </el-descriptions-item>
        <el-descriptions-item label="格式">
          {{ result.fileFormat }}
        </el-descriptions-item>
        <el-descriptions-item label="数据集版本">
          {{ result.datasetVersion || '未提供' }}
        </el-descriptions-item>
        <el-descriptions-item label="开始时间">
          {{ formatTime(result.startedAt) }}
        </el-descriptions-item>
        <el-descriptions-item label="结束时间">
          {{ formatTime(result.finishedAt) }}
        </el-descriptions-item>
      </el-descriptions>

      <div class="statistics">
        <div class="stat">
          <span>插件组总数</span>
          <strong>{{ result.totalPlugins }}</strong>
        </div>
        <div class="stat success">
          <span>成功导入</span>
          <strong>{{ result.successCount }}</strong>
        </div>
        <div class="stat warning">
          <span>跳过</span>
          <strong>{{ result.skippedCount }}</strong>
        </div>
        <div class="stat danger">
          <span>失败</span>
          <strong>{{ result.failedCount }}</strong>
        </div>
      </div>

      <el-alert
        v-if="result.failedCount > 0"
        type="warning"
        :closable="false"
        show-icon
        title="本批存在失败插件组，可在批次详情中查看错误明细"
      />
      <el-alert
        v-else
        type="success"
        :closable="false"
        show-icon
        title="本批未报告失败插件组"
      />

      <div class="batch-next">
        <span>后续可使用批次 ID 启动指定批次分析：</span>
        <el-tag effect="plain" size="large">{{ result.batchId }}</el-tag>
        <el-button
          type="primary"
          link
          @click="$router.push({
            path: '/admin/analysis',
            query: { batchId: String(result.batchId) }
          })"
        >
          前往全量分析
        </el-button>
        <el-button
          link
          @click="openBatchDetails(result.batchId)"
        >
          查看本批明细
        </el-button>
      </div>
    </el-card>

    <el-card class="section-card">
      <template #header>
        <div class="card-header">
          <strong>导入批次历史</strong>
          <el-tag type="info">
            共 {{ batchHistory?.totalElements ?? 0 }} 个批次
          </el-tag>
        </div>
      </template>

      <div class="filter-row">
        <el-select
          v-model="historyStatus"
          clearable
          placeholder="全部批次状态"
          style="width: 180px"
          @change="onHistoryStatusChange"
        >
          <el-option label="处理中" value="PROCESSING" />
          <el-option label="全部完成" value="COMPLETED" />
          <el-option label="部分成功" value="PARTIAL" />
          <el-option label="失败" value="FAILED" />
        </el-select>

        <el-button
          :loading="historyLoading"
          @click="loadBatchHistory"
        >
          查询
        </el-button>
      </div>

      <el-alert
        v-if="historyError"
        class="table-alert"
        type="error"
        :title="historyError"
        :closable="false"
        show-icon
      />

      <el-table
        v-loading="historyLoading"
        :data="batchHistory?.content ?? []"
        stripe
        border
        row-key="batchId"
        empty-text="暂无导入批次记录"
      >
        <el-table-column prop="batchId" label="批次 ID" width="95" />
        <el-table-column
          prop="fileName"
          label="文件名"
          min-width="180"
          show-overflow-tooltip
        />
        <el-table-column prop="fileFormat" label="格式" width="85" />
        <el-table-column label="状态" width="105">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="插件组统计" min-width="190">
          <template #default="{ row }">
            <span class="count-success">成功 {{ row.successCount }}</span>
            <span class="count-warning">跳过 {{ row.skippedCount }}</span>
            <span class="count-danger">失败 {{ row.failedCount }}</span>
          </template>
        </el-table-column>
        <el-table-column
          prop="createdByUsername"
          label="导入操作者"
          width="120"
        >
          <template #default="{ row }">
            {{ displayValue(row.createdByUsername) }}
          </template>
        </el-table-column>
        <el-table-column label="开始时间" min-width="165">
          <template #default="{ row }">
            {{ formatTime(row.startedAt) }}
          </template>
        </el-table-column>
        <el-table-column label="结束时间" min-width="165">
          <template #default="{ row }">
            {{ formatTime(row.finishedAt) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              type="primary"
              link
              @click="openBatchDetails(row.batchId)"
            >
              查看详情
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrap">
        <el-pagination
          v-if="batchHistory && batchHistory.totalElements > 0"
          background
          layout="total, sizes, prev, pager, next"
          :current-page="historyPage + 1"
          :page-size="historySize"
          :page-sizes="[10, 20, 50]"
          :total="batchHistory.totalElements"
          @current-change="onHistoryPageChange"
          @size-change="onHistorySizeChange"
        />
      </div>
    </el-card>

    <el-drawer
      v-model="detailVisible"
      :title="detailTitle"
      size="78%"
      destroy-on-close
    >
      <div v-loading="batchDetailLoading" class="drawer-content">
        <template v-if="batchDetail">
          <div class="drawer-section">
            <div class="section-heading">
              <h3>批次信息</h3>
              <el-tag :type="statusType(batchDetail.status)">
                {{ statusLabel(batchDetail.status) }}
              </el-tag>
            </div>

            <el-descriptions :column="2" border>
              <el-descriptions-item label="批次 ID">
                {{ batchDetail.batchId }}
              </el-descriptions-item>
              <el-descriptions-item label="文件名">
                {{ batchDetail.fileName }}
              </el-descriptions-item>
              <el-descriptions-item label="文件格式">
                {{ batchDetail.fileFormat }}
              </el-descriptions-item>
              <el-descriptions-item label="数据集版本">
                {{ displayValue(batchDetail.datasetVersion) }}
              </el-descriptions-item>
              <el-descriptions-item label="SHA-256" :span="2">
                <span class="hash-value">
                  {{ displayValue(batchDetail.fileSha256) }}
                </span>
              </el-descriptions-item>
              <el-descriptions-item label="导入操作者">
                {{ displayValue(batchDetail.createdByUsername) }}
              </el-descriptions-item>
              <el-descriptions-item label="操作者 ID">
                {{ displayValue(batchDetail.createdById) }}
              </el-descriptions-item>
              <el-descriptions-item label="开始时间">
                {{ formatTime(batchDetail.startedAt) }}
              </el-descriptions-item>
              <el-descriptions-item label="结束时间">
                {{ formatTime(batchDetail.finishedAt) }}
              </el-descriptions-item>
            </el-descriptions>

            <div class="statistics">
              <div class="stat">
                <span>插件组总数</span>
                <strong>{{ batchDetail.totalPlugins }}</strong>
              </div>
              <div class="stat success">
                <span>成功导入</span>
                <strong>{{ batchDetail.successCount }}</strong>
              </div>
              <div class="stat warning">
                <span>跳过</span>
                <strong>{{ batchDetail.skippedCount }}</strong>
              </div>
              <div class="stat danger">
                <span>失败</span>
                <strong>{{ batchDetail.failedCount }}</strong>
              </div>
            </div>

            <div class="download-actions">
              <span class="muted">下载本批失败明细：</span>
              <el-button
                type="primary"
                plain
                :disabled="batchDetail.failedCount <= 0 || downloading !== null"
                :loading="downloading === `${batchDetail.batchId}-csv`"
                @click="exportErrors('csv')"
              >
                下载 CSV
              </el-button>
              <el-button
                type="primary"
                plain
                :disabled="batchDetail.failedCount <= 0 || downloading !== null"
                :loading="downloading === `${batchDetail.batchId}-json`"
                @click="exportErrors('json')"
              >
                下载 JSON
              </el-button>
            </div>
          </div>
        </template>

        <el-divider />

        <div class="drawer-section">
          <div class="section-heading">
            <h3>插件组导入明细</h3>
            <span class="muted">
              共 {{ detailResult?.totalElements ?? 0 }} 条
            </span>
          </div>

          <div class="filter-row">
            <el-select
              v-model="detailStatus"
              clearable
              placeholder="全部明细状态"
              style="width: 180px"
              @change="onDetailStatusChange"
            >
              <el-option label="已导入" value="IMPORTED" />
              <el-option label="已跳过" value="SKIPPED" />
              <el-option label="失败" value="FAILED" />
            </el-select>

            <el-button
              :loading="detailLoading"
              @click="reloadBatchDetailRows"
            >
              查询明细
            </el-button>
          </div>

          <el-alert
            v-if="detailError"
            class="table-alert"
            type="error"
            :title="detailError"
            :closable="false"
            show-icon
          />

          <el-table
            v-loading="detailLoading"
            :data="detailResult?.content ?? []"
            stripe
            border
            row-key="detailId"
            empty-text="暂无插件组明细"
          >
            <el-table-column prop="detailId" label="明细 ID" width="90" />
            <el-table-column
              prop="recordNumber"
              label="文件记录号"
              width="105"
            />
            <el-table-column
              prop="pluginKey"
              label="插件标识"
              min-width="150"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ displayValue(row.pluginKey) }}
              </template>
            </el-table-column>
            <el-table-column
              prop="pluginName"
              label="插件名称"
              min-width="140"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ displayValue(row.pluginName) }}
              </template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="statusType(row.status)">
                  {{ statusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column
              prop="errorCode"
              label="错误码"
              min-width="130"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ displayValue(row.errorCode) }}
              </template>
            </el-table-column>
            <el-table-column
              prop="fieldPath"
              label="字段路径"
              min-width="160"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ displayValue(row.fieldPath) }}
              </template>
            </el-table-column>
            <el-table-column
              prop="errorMessage"
              label="错误原因"
              min-width="240"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ displayValue(row.errorMessage) }}
              </template>
            </el-table-column>
            <el-table-column label="记录时间" min-width="165">
              <template #default="{ row }">
                {{ formatTime(row.createdAt) }}
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-wrap">
            <el-pagination
              v-if="detailResult && detailResult.totalElements > 0"
              background
              layout="total, sizes, prev, pager, next"
              :current-page="detailPage + 1"
              :page-size="detailSize"
              :page-sizes="[10, 20, 50]"
              :total="detailResult.totalElements"
              @current-change="onDetailPageChange"
              @size-change="onDetailSizeChange"
            />
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.page-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}

h2 {
  margin: 0 0 8px;
  font-size: 22px;
}

p,
.muted {
  color: var(--el-text-color-secondary);
}

.section-card {
  margin-top: 2px;
}

.upload-icon {
  font-size: 34px;
  color: var(--el-color-primary);
  margin-bottom: 10px;
}

.actions {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 18px;
  flex-wrap: wrap;
}

.result-alert,
.table-alert {
  margin-top: 16px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.statistics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin: 18px 0;
}

.stat {
  padding: 16px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.stat span {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.stat strong {
  font-size: 25px;
}

.stat.success strong,
.count-success {
  color: var(--el-color-success);
}

.stat.warning strong,
.count-warning {
  color: var(--el-color-warning);
}

.stat.danger strong,
.count-danger {
  color: var(--el-color-danger);
}

.count-success,
.count-warning,
.count-danger {
  margin-right: 9px;
  white-space: nowrap;
}

.batch-next {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 18px;
}

.filter-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}

.drawer-content {
  min-height: 240px;
}

.drawer-section {
  margin-bottom: 22px;
}

.section-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

.section-heading h3 {
  margin: 0;
  font-size: 16px;
}

.hash-value {
  word-break: break-all;
  font-family: var(--el-font-family);
}

.download-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 16px;
}

@media (max-width: 900px) {
  .statistics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .page-heading {
    align-items: flex-start;
  }
}

@media (max-width: 760px) {
  .page-heading {
    flex-direction: column;
  }

  .pagination-wrap {
    justify-content: flex-start;
    overflow-x: auto;
  }
}
</style>
