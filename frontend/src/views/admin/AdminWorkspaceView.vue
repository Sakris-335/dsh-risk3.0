<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import { ApiHttpError } from '../../api/http'
import { getAdminStatistics } from '../../api/dashboard'
import {
  createAdminDshVersion,
  createAdminUser,
  getAdminDshVersions,
  getAdminUsers,
  resetAdminUserPassword,
  updateAdminDshVersion,
  updateAdminDshVersionStatus,
  updateAdminUserStatus,
  type DshVersionCreateRequest,
  type DshVersionUpdateRequest
} from '../../api/admin'

import type {
  AdminStatistics,
  AdminUser,
  DshVersion
} from '../../types/api'

type AdminSection = 'overview' | 'hosts' | 'users'
type HostDialogMode = 'create' | 'edit'

const route = useRoute()
const router = useRouter()

const activeSection = computed<AdminSection>(() => {
  if (route.path === '/admin/hosts') {
    return 'hosts'
  }

  if (route.path === '/admin/users') {
    return 'users'
  }

  return 'overview'
})

const loading = ref(false)
const submitting = ref(false)
const errorMessage = ref('')

const statistics = ref<AdminStatistics | null>(null)
const hostVersions = ref<DshVersion[]>([])
const users = ref<AdminUser[]>([])

const statisticItems = computed(() => {
  if (!statistics.value) {
    return []
  }

  const data = statistics.value

  return [
    { label: '插件总数', value: data.totalPlugins },
    { label: '已发布插件', value: data.publishedPlugins },
    { label: '有效插件版本', value: data.activePluginVersions },
    { label: '待审核任务', value: data.pendingReviewTasks },
    { label: '已审核兼容声明', value: data.verifiedCompatibilityClaims },
    { label: '有效人工关系', value: data.effectiveManualRelations },
    { label: '检测历史记录', value: data.totalCheckRecords }
  ]
})

const hostDialogVisible = ref(false)
const hostDialogMode = ref<HostDialogMode>('create')
const editingHostId = ref<number | null>(null)

const hostForm = reactive({
  version: '',
  channel: 'STABLE' as 'STABLE' | 'PRERELEASE',
  releaseDate: '',
  sourceUrl: ''
})

const createUserDialogVisible = ref(false)
const createUserForm = reactive({
  username: '',
  password: '',
  displayName: '',
  role: 'PUBLISHER' as 'ADMIN' | 'PUBLISHER'
})

const resetPasswordDialogVisible = ref(false)
const resettingUser = ref<AdminUser | null>(null)
const newPassword = ref('')

const reservedUsername = 'system-metadata-import'

function getErrorMessage(error: unknown): string {
  if (error instanceof ApiHttpError) {
    if (error.status === 401) {
      return '登录状态已失效，请重新登录后再试。'
    }

    if (error.status === 403) {
      return '当前账号没有管理员权限，无法访问此管理功能。'
    }

    if (error.status === 404) {
      return '目标资源不存在，或已被删除。'
    }

    if (error.status === 400 || error.status === 409) {
      return error.message || '请求不符合当前业务规则，请检查输入内容。'
    }

    return error.message || '服务器处理请求失败。'
  }

  return error instanceof Error
    ? error.message
    : '操作失败，请稍后重试。'
}

function showOperationError(error: unknown) {
  ElMessage.error(getErrorMessage(error))
}

async function loadCurrentSection() {
  loading.value = true
  errorMessage.value = ''

  try {
    if (activeSection.value === 'overview') {
      statistics.value = await getAdminStatistics()
    } else if (activeSection.value === 'hosts') {
      hostVersions.value = await getAdminDshVersions()
    } else {
      users.value = await getAdminUsers()
    }
  } catch (error) {
    errorMessage.value = getErrorMessage(error)
  } finally {
    loading.value = false
  }
}

function handleTabChange(name: string | number) {
  const paths: Record<string, string> = {
    overview: '/admin',
    hosts: '/admin/hosts',
    users: '/admin/users'
  }

  const target = paths[String(name)]

  if (target && target !== route.path) {
    router.push(target)
  }
}

function refresh() {
  loadCurrentSection()
}

function formatDateTime(value?: string | null): string {
  if (!value) {
    return '—'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString()
}

function formatDate(value?: string | null): string {
  if (!value) {
    return '—'
  }

  return value
}

function hostChannelLabel(channel: string): string {
  return channel === 'STABLE' ? '稳定版' : '预发布版'
}

function hostStatusLabel(status: string): string {
  return status === 'ACTIVE' ? '有效' : '已归档'
}

function userRoleLabel(role: string): string {
  return role === 'ADMIN' ? '管理员' : '插件发布者'
}

function userStatusLabel(status: string): string {
  return status === 'ACTIVE' ? '启用' : '禁用'
}

function resetHostForm() {
  hostForm.version = ''
  hostForm.channel = 'STABLE'
  hostForm.releaseDate = ''
  hostForm.sourceUrl = ''
  editingHostId.value = null
}

function openCreateHostDialog() {
  resetHostForm()
  hostDialogMode.value = 'create'
  hostDialogVisible.value = true
}

function openEditHostDialog(row: DshVersion) {
  resetHostForm()
  hostDialogMode.value = 'edit'
  editingHostId.value = row.id
  hostForm.version = row.version
  hostForm.channel =
    row.channel === 'PRERELEASE' ? 'PRERELEASE' : 'STABLE'
  hostForm.releaseDate = row.releaseDate || ''
  hostForm.sourceUrl = row.sourceUrl || ''
  hostDialogVisible.value = true
}

function validateSourceUrl(value: string): boolean {
  if (!value.trim()) {
    return true
  }

  try {
    const url = new URL(value.trim())

    return (
      (url.protocol === 'http:' || url.protocol === 'https:') &&
      Boolean(url.hostname) &&
      !url.username &&
      !url.password
    )
  } catch {
    return false
  }
}

async function submitHostForm() {
  if (submitting.value) {
    return
  }

  if (hostDialogMode.value === 'create') {
    if (!hostForm.version.trim()) {
      ElMessage.warning('请输入宿主版本号。')
      return
    }

    if (hostForm.version.trim().length > 80) {
      ElMessage.warning('宿主版本号不能超过80个字符。')
      return
    }
  }

  if (!validateSourceUrl(hostForm.sourceUrl)) {
    ElMessage.warning('来源链接必须是有效的 HTTP/HTTPS 地址。')
    return
  }

  if (hostForm.sourceUrl.trim().length > 500) {
    ElMessage.warning('来源链接不能超过500个字符。')
    return
  }

  submitting.value = true

  try {
    if (hostDialogMode.value === 'create') {
      const request: DshVersionCreateRequest = {
        version: hostForm.version.trim(),
        channel: hostForm.channel,
        releaseDate: hostForm.releaseDate || null,
        sourceUrl: hostForm.sourceUrl.trim() || null
      }

      await createAdminDshVersion(request)

      ElMessage.success(
        '宿主版本创建成功，系统已在创建事务中生成相应的重新确认请求。'
      )
    } else {
      if (editingHostId.value === null) {
        ElMessage.error('未找到待编辑的宿主版本。')
        return
      }

      const request: DshVersionUpdateRequest = {
        channel: hostForm.channel,
        releaseDate: hostForm.releaseDate || null,
        sourceUrl: hostForm.sourceUrl.trim() || null
      }

      await updateAdminDshVersion(editingHostId.value, request)
      ElMessage.success('宿主版本信息已更新。')
    }

    hostDialogVisible.value = false
    await loadCurrentSection()
  } catch (error) {
    showOperationError(error)
  } finally {
    submitting.value = false
  }
}

async function toggleHostStatus(row: DshVersion) {
  const nextStatus =
    row.status === 'ACTIVE' ? 'ARCHIVED' : 'ACTIVE'

  const actionText = nextStatus === 'ARCHIVED' ? '归档' : '恢复'

  try {
    await ElMessageBox.confirm(
      `确定要${actionText}宿主版本 ${row.version} 吗？`,
      `${actionText}宿主版本`,
      {
        type: 'warning',
        confirmButtonText: `确认${actionText}`,
        cancelButtonText: '取消'
      }
    )

    await updateAdminDshVersionStatus(row.id, nextStatus)

    ElMessage.success(`宿主版本${actionText}成功。`)
    await loadCurrentSection()
  } catch (error) {
    if (error === 'cancel' || error === 'close') {
      return
    }

    showOperationError(error)
  }
}

function resetCreateUserForm() {
  createUserForm.username = ''
  createUserForm.password = ''
  createUserForm.displayName = ''
  createUserForm.role = 'PUBLISHER'
}

function openCreateUserDialog() {
  resetCreateUserForm()
  createUserDialogVisible.value = true
}

function validatePassword(password: string): string | null {
  if (password.length < 12 || password.length > 72) {
    return '密码长度必须在12到72个字符之间。'
  }

  if (new TextEncoder().encode(password).length > 72) {
    return '密码 UTF-8 编码长度不能超过72字节。'
  }

  if (!/[A-Z]/.test(password)) {
    return '密码必须包含至少一个大写字母。'
  }

  if (!/[a-z]/.test(password)) {
    return '密码必须包含至少一个小写字母。'
  }

  if (!/[0-9]/.test(password)) {
    return '密码必须包含至少一个数字。'
  }

  if (!/[^A-Za-z0-9]/.test(password)) {
    return '密码必须包含至少一个特殊字符。'
  }

  return null
}

async function submitCreateUser() {
  if (submitting.value) {
    return
  }

  const username = createUserForm.username.trim()

  if (!/^[A-Za-z0-9._-]{3,50}$/.test(username)) {
    ElMessage.warning(
      '用户名长度为3到50位，只能包含字母、数字、点、下划线和连字符。'
    )
    return
  }

  if (username.toLowerCase() === reservedUsername) {
    ElMessage.warning('该用户名为系统保留账号，不允许创建。')
    return
  }

  if (createUserForm.displayName.trim().length > 50) {
    ElMessage.warning('显示名称不能超过50个字符。')
    return
  }

  const passwordError = validatePassword(createUserForm.password)

  if (passwordError) {
    ElMessage.warning(passwordError)
    return
  }

  submitting.value = true

  try {
    await createAdminUser({
      username,
      password: createUserForm.password,
      displayName: createUserForm.displayName.trim() || null,
      role: createUserForm.role
    })

    ElMessage.success('账号创建成功。')
    createUserDialogVisible.value = false
    resetCreateUserForm()
    await loadCurrentSection()
  } catch (error) {
    showOperationError(error)
  } finally {
    submitting.value = false
  }
}

function openResetPasswordDialog(row: AdminUser) {
  if (row.username.toLowerCase() === reservedUsername) {
    ElMessage.warning('系统元数据导入账号不允许通过此功能重置密码。')
    return
  }

  resettingUser.value = row
  newPassword.value = ''
  resetPasswordDialogVisible.value = true
}

async function submitResetPassword() {
  if (submitting.value) {
    return
  }

  if (!resettingUser.value) {
    return
  }

  const passwordError = validatePassword(newPassword.value)

  if (passwordError) {
    ElMessage.warning(passwordError)
    return
  }

  try {
    await ElMessageBox.confirm(
      `确定重置账号 ${resettingUser.value.username} 的密码吗？重置后，该账号此前签发的 JWT 将立即失效。`,
      '确认重置密码',
      {
        type: 'warning',
        confirmButtonText: '确认重置',
        cancelButtonText: '取消'
      }
    )
  } catch {
    return
  }

  submitting.value = true

  try {
    await resetAdminUserPassword(resettingUser.value.id, {
      newPassword: newPassword.value
    })

    ElMessage.success('密码重置成功，原有登录会话已失效。')

    resetPasswordDialogVisible.value = false
    newPassword.value = ''
    resettingUser.value = null

    await loadCurrentSection()
  } catch (error) {
    showOperationError(error)
  } finally {
    submitting.value = false
  }
}

async function toggleUserStatus(row: AdminUser) {
  if (row.username.toLowerCase() === reservedUsername) {
    ElMessage.warning('系统元数据导入账号受保护，不能修改状态。')
    return
  }

  const nextStatus =
    row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'

  const actionText = nextStatus === 'DISABLED' ? '禁用' : '启用'

  try {
    await ElMessageBox.confirm(
      `确定${actionText}账号 ${row.username} 吗？${nextStatus === 'DISABLED' ? '禁用后该账号的现有登录会话将失效。' : ''}`,
      `${actionText}账号`,
      {
        type: 'warning',
        confirmButtonText: `确认${actionText}`,
        cancelButtonText: '取消'
      }
    )

    await updateAdminUserStatus(row.id, nextStatus)

    ElMessage.success(`账号${actionText}成功。`)
    await loadCurrentSection()
  } catch (error) {
    if (error === 'cancel' || error === 'close') {
      return
    }

    showOperationError(error)
  }
}

watch(activeSection, () => {
  loadCurrentSection()
})

onMounted(() => {
  loadCurrentSection()
})
</script>

<template>
  <div class="admin-workspace" v-loading="loading">
    <div class="page-heading">
      <div>
        <h1>管理员工作台</h1>
        <p>系统运行统计、宿主版本维护与系统账号管理。</p>
      </div>

      <el-button
        :loading="loading"
        @click="refresh"
      >
        刷新当前页面
      </el-button>
    </div>

    <el-tabs
      :model-value="activeSection"
      @tab-change="handleTabChange"
    >
      <el-tab-pane
        label="管理概览"
        name="overview"
      />
      <el-tab-pane
        label="宿主版本管理"
        name="hosts"
      />
      <el-tab-pane
        label="账号管理"
        name="users"
      />
    </el-tabs>

    <el-alert
      v-if="errorMessage"
      :title="errorMessage"
      type="error"
      show-icon
      :closable="false"
      class="error-alert"
    >
      <template #default>
        <span v-if="errorMessage.includes('401') || errorMessage.includes('登录状态')">
          请重新登录后再访问管理员功能。
        </span>
        <span v-else-if="errorMessage.includes('403') || errorMessage.includes('管理员权限')">
          前端不会自行判断账号角色，管理员权限由后端接口校验。
        </span>
      </template>
    </el-alert>

    <template v-if="!errorMessage && activeSection === 'overview'">
      <section class="content-section">
        <div class="section-heading">
          <div>
            <h2>系统统计</h2>
            <p>数据来自管理员统计概览接口。</p>
          </div>
        </div>

        <div
          v-if="statistics"
          class="statistics-grid"
        >
          <div
            v-for="item in statisticItems"
            :key="item.label"
            class="statistics-card"
          >
            <span>{{ item.label }}</span>
            <strong>{{ item.value.toLocaleString() }}</strong>
          </div>
        </div>

        <el-empty
          v-else
          description="暂无统计数据"
        />
      </section>

      <section class="content-section">
        <div class="section-heading">
          <div>
            <h2>管理入口</h2>
            <p>选择需要维护的管理模块。</p>
          </div>
        </div>

        <div class="management-entry-grid">
          <button
            type="button"
            class="management-entry"
            @click="router.push('/admin/hosts')"
          >
            <strong>宿主版本管理</strong>
            <span>新增、编辑、归档和恢复 DSH 宿主版本。</span>
          </button>

          <button
            type="button"
            class="management-entry"
            @click="router.push('/admin/users')"
          >
            <strong>账号管理</strong>
            <span>创建账号、查看角色状态、重置密码和启停账号。</span>
          </button>
        </div>
      </section>
    </template>

    <template v-if="!errorMessage && activeSection === 'hosts'">
      <section class="content-section">
        <div class="section-heading">
          <div>
            <h2>宿主版本列表</h2>
            <p>同时展示 ACTIVE 和 ARCHIVED 状态的宿主版本。</p>
          </div>

          <el-button
            type="primary"
            @click="openCreateHostDialog"
          >
            新增宿主版本
          </el-button>
        </div>

        <el-table
          :data="hostVersions"
          stripe
          border
          empty-text="暂无宿主版本"
        >
          <el-table-column
            prop="version"
            label="版本号"
            min-width="130"
          />

          <el-table-column
            label="发布渠道"
            min-width="110"
          >
            <template #default="{ row }">
              {{ hostChannelLabel(row.channel) }}
            </template>
          </el-table-column>

          <el-table-column
            label="发布日期"
            min-width="120"
          >
            <template #default="{ row }">
              {{ formatDate(row.releaseDate) }}
            </template>
          </el-table-column>

          <el-table-column
            label="来源链接"
            min-width="180"
          >
            <template #default="{ row }">
              <el-link
                v-if="row.sourceUrl"
                :href="row.sourceUrl"
                target="_blank"
                rel="noopener noreferrer"
                type="primary"
              >
                查看来源
              </el-link>
              <span v-else>—</span>
            </template>
          </el-table-column>

          <el-table-column
            label="状态"
            min-width="100"
          >
            <template #default="{ row }">
              <el-tag
                :type="row.status === 'ACTIVE' ? 'success' : 'info'"
              >
                {{ hostStatusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column
            label="创建时间"
            min-width="180"
          >
            <template #default="{ row }">
              {{ formatDateTime(row.createdAt) }}
            </template>
          </el-table-column>

          <el-table-column
            label="操作"
            fixed="right"
            width="180"
          >
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                @click="openEditHostDialog(row)"
              >
                编辑
              </el-button>

              <el-button
                link
                :type="row.status === 'ACTIVE' ? 'danger' : 'success'"
                @click="toggleHostStatus(row)"
              >
                {{ row.status === 'ACTIVE' ? '归档' : '恢复' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </template>

    <template v-if="!errorMessage && activeSection === 'users'">
      <section class="content-section">
        <div class="section-heading">
          <div>
            <h2>系统账号</h2>
            <p>角色为账号创建时确定的角色；当前后端没有提供角色修改接口。</p>
          </div>

          <el-button
            type="primary"
            @click="openCreateUserDialog"
          >
            创建账号
          </el-button>
        </div>

        <el-table
          :data="users"
          stripe
          border
          empty-text="暂无系统账号"
        >
          <el-table-column
            prop="username"
            label="用户名"
            min-width="170"
          />

          <el-table-column
            prop="displayName"
            label="显示名称"
            min-width="130"
          >
            <template #default="{ row }">
              {{ row.displayName || '—' }}
            </template>
          </el-table-column>

          <el-table-column
            label="角色"
            min-width="120"
          >
            <template #default="{ row }">
              <el-tag
                :type="row.role === 'ADMIN' ? 'warning' : 'info'"
              >
                {{ userRoleLabel(row.role) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column
            label="账号状态"
            min-width="100"
          >
            <template #default="{ row }">
              <el-tag
                :type="row.status === 'ACTIVE' ? 'success' : 'danger'"
              >
                {{ userStatusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column
            label="创建时间"
            min-width="180"
          >
            <template #default="{ row }">
              {{ formatDateTime(row.createdAt) }}
            </template>
          </el-table-column>

          <el-table-column
            label="更新时间"
            min-width="180"
          >
            <template #default="{ row }">
              {{ formatDateTime(row.updatedAt) }}
            </template>
          </el-table-column>

          <el-table-column
            label="操作"
            fixed="right"
            width="210"
          >
            <template #default="{ row }">
              <template v-if="row.username.toLowerCase() !== reservedUsername">
                <el-button
                  link
                  type="primary"
                  @click="openResetPasswordDialog(row)"
                >
                  重置密码
                </el-button>

                <el-button
                  link
                  :type="row.status === 'ACTIVE' ? 'danger' : 'success'"
                  @click="toggleUserStatus(row)"
                >
                  {{ row.status === 'ACTIVE' ? '禁用' : '启用' }}
                </el-button>
              </template>

              <el-tag
                v-else
                type="info"
              >
                系统保留账号
              </el-tag>
            </template>
          </el-table-column>
        </el-table>

        <el-alert
          class="table-note"
          type="info"
          show-icon
          :closable="false"
          title="账号安全说明"
          description="重置密码或禁用账号会使其已有 JWT 会话失效。系统保留账号 system-metadata-import 不允许通过此页面修改。管理员不能禁用自己或最后一个有效管理员，最终规则由后端执行。"
        />
      </section>
    </template>

    <el-dialog
      v-model="hostDialogVisible"
      :title="hostDialogMode === 'create' ? '新增宿主版本' : '编辑宿主版本'"
      width="560px"
      destroy-on-close
    >
      <el-alert
        v-if="hostDialogMode === 'create'"
        type="warning"
        show-icon
        :closable="false"
        class="dialog-alert"
        title="创建联动提示"
        description="创建宿主版本时，后端会在同一事务中为已发布插件的 ACTIVE 版本生成重新确认请求。"
      />

      <el-form
        label-position="top"
        @submit.prevent="submitHostForm"
      >
        <el-form-item
          v-if="hostDialogMode === 'create'"
          label="宿主版本号"
          required
        >
          <el-input
            v-model="hostForm.version"
            maxlength="80"
            show-word-limit
            placeholder="例如：3.0.0"
          />
        </el-form-item>

        <el-form-item
          v-else
          label="宿主版本号"
        >
          <el-input
            :model-value="hostForm.version"
            disabled
          />
          <div class="field-tip">
            后端不允许修改已创建宿主版本的版本号。
          </div>
        </el-form-item>

        <el-form-item
          label="发布渠道"
          required
        >
          <el-select
            v-model="hostForm.channel"
            class="full-width"
          >
            <el-option
              label="稳定版"
              value="STABLE"
            />
            <el-option
              label="预发布版"
              value="PRERELEASE"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="发布日期">
          <el-date-picker
            v-model="hostForm.releaseDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择发布日期"
            class="full-width"
          />
        </el-form-item>

        <el-form-item label="来源链接">
          <el-input
            v-model="hostForm.sourceUrl"
            maxlength="500"
            show-word-limit
            placeholder="https://..."
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="hostDialogVisible = false">
          取消
        </el-button>

        <el-button
          type="primary"
          :loading="submitting"
          @click="submitHostForm"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="createUserDialogVisible"
      title="创建系统账号"
      width="520px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-form-item
          label="用户名"
          required
        >
          <el-input
            v-model="createUserForm.username"
            maxlength="50"
            autocomplete="off"
            placeholder="3～50位字母、数字、点、下划线或连字符"
          />
        </el-form-item>

        <el-form-item
          label="初始密码"
          required
        >
          <el-input
            v-model="createUserForm.password"
            type="password"
            show-password
            maxlength="72"
            autocomplete="new-password"
            placeholder="至少12位，包含大小写字母、数字和特殊字符"
          />
        </el-form-item>

        <el-form-item label="显示名称">
          <el-input
            v-model="createUserForm.displayName"
            maxlength="50"
            placeholder="可选"
          />
        </el-form-item>

        <el-form-item
          label="账号角色"
          required
        >
          <el-select
            v-model="createUserForm.role"
            class="full-width"
          >
            <el-option
              label="插件发布者"
              value="PUBLISHER"
            />
            <el-option
              label="系统管理员"
              value="ADMIN"
            />
          </el-select>
        </el-form-item>
      </el-form>

      <el-alert
        type="info"
        show-icon
        :closable="false"
        title="密码不会在创建后再次展示，请安全告知账号使用者。"
      />

      <template #footer>
        <el-button @click="createUserDialogVisible = false">
          取消
        </el-button>

        <el-button
          type="primary"
          :loading="submitting"
          @click="submitCreateUser"
        >
          创建账号
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="resetPasswordDialogVisible"
      title="重置账号密码"
      width="480px"
      destroy-on-close
    >
      <p>
        正在重置账号：
        <strong>{{ resettingUser?.username }}</strong>
      </p>

      <el-form label-position="top">
        <el-form-item
          label="新密码"
          required
        >
          <el-input
            v-model="newPassword"
            type="password"
            show-password
            maxlength="72"
            autocomplete="new-password"
            placeholder="至少12位，包含大小写字母、数字和特殊字符"
          />
        </el-form-item>
      </el-form>

      <el-alert
        type="warning"
        show-icon
        :closable="false"
        title="重置成功后，该账号此前签发的 JWT 会立即失效，需要重新登录。"
      />

      <template #footer>
        <el-button @click="resetPasswordDialogVisible = false">
          取消
        </el-button>

        <el-button
          type="primary"
          :loading="submitting"
          @click="submitResetPassword"
        >
          确认重置
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.admin-workspace {
  min-height: 400px;
}

.page-heading,
.section-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.page-heading {
  margin-bottom: 22px;
}

.page-heading h1,
.section-heading h2 {
  margin: 0;
  color: var(--el-text-color-primary);
}

.page-heading h1 {
  font-size: 24px;
}

.page-heading p,
.section-heading p {
  margin: 8px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.content-section {
  margin-top: 22px;
  padding: 22px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  background: var(--el-bg-color);
}

.section-heading {
  margin-bottom: 18px;
}

.statistics-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.statistics-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 100px;
  padding: 18px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-fill-color-blank);
}

.statistics-card span {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.statistics-card strong {
  color: var(--el-text-color-primary);
  font-size: 26px;
  font-weight: 650;
}

.management-entry-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.management-entry {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 20px;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
  text-align: left;
  cursor: pointer;
}

.management-entry:hover {
  border-color: var(--el-color-primary);
  background: var(--el-fill-color-light);
}

.management-entry strong {
  font-size: 16px;
}

.management-entry span,
.field-tip {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.error-alert,
.dialog-alert,
.table-note {
  margin: 16px 0;
}

.full-width {
  width: 100%;
}

@media (max-width: 900px) {
  .statistics-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .page-heading,
  .section-heading {
    align-items: flex-start;
    flex-direction: column;
  }

  .statistics-grid,
  .management-entry-grid {
    grid-template-columns: 1fr;
  }

  .content-section {
    padding: 14px;
  }
}
</style>
