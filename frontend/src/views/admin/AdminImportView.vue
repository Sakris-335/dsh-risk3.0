<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ApiHttpError } from '../../api/http'
import { uploadMetadataFile } from '../../api/admin-pipeline'
import type { MetadataImportBatch } from '../../types/api'

const selectedFile = ref<File | null>(null)
const uploading = ref(false)
const result = ref<MetadataImportBatch | null>(null)
const errorMessage = ref('')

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

async function submitImport() {
  if (!selectedFile.value || uploading.value) return

  uploading.value = true
  errorMessage.value = ''

  try {
    result.value = await uploadMetadataFile(selectedFile.value)
    ElMessage.success('文件处理完成，已返回导入批次结果')
  } catch (error) {
    errorMessage.value = error instanceof ApiHttpError
      ? error.message
      : '导入请求失败，请检查文件或后端服务'
  } finally {
    uploading.value = false
  }
}

function statusLabel(status: string) {
  const labels: Record<string, string> = {
    PROCESSING: '处理中',
    COMPLETED: '全部完成',
    PARTIAL: '部分成功',
    FAILED: '失败'
  }
  return labels[status] || status
}

function statusType(status: string) {
  if (status === 'COMPLETED') return 'success'
  if (status === 'PARTIAL') return 'warning'
  if (status === 'FAILED') return 'danger'
  return 'info'
}

function formatTime(value?: string | null) {
  return value ? new Date(value).toLocaleString() : '—'
}
</script>

<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <h2>元数据导入</h2>
        <p>上传插件元数据文件，系统会逐插件组解析、校验和写入。</p>
      </div>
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
        :on-remove="() => { selectedFile = null }"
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
        title="本批存在失败插件组"
      >
        当前上传接口只返回批次汇总，不返回错误明细。
        失败数量已按后端统计展示；详细错误列表需要后续补充批次明细查询接口。
      </el-alert>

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
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.page { display: flex; flex-direction: column; gap: 18px; }
.page-heading { display: flex; justify-content: space-between; align-items: center; }
h2 { margin: 0 0 8px; font-size: 22px; }
p, .muted { color: var(--el-text-color-secondary); }
.section-card { margin-top: 2px; }
.upload-icon { font-size: 34px; color: var(--el-color-primary); margin-bottom: 10px; }
.actions { display: flex; align-items: center; gap: 14px; margin-top: 18px; flex-wrap: wrap; }
.result-alert { margin-top: 16px; }
.card-header { display: flex; align-items: center; justify-content: space-between; }
.statistics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin: 18px 0; }
.stat { padding: 16px; border-radius: 8px; background: var(--el-fill-color-light); display: flex; flex-direction: column; gap: 8px; }
.stat span { color: var(--el-text-color-secondary); font-size: 13px; }
.stat strong { font-size: 25px; }
.stat.success strong { color: var(--el-color-success); }
.stat.warning strong { color: var(--el-color-warning); }
.stat.danger strong { color: var(--el-color-danger); }
.batch-next { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 18px; }
@media (max-width: 760px) { .statistics { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
