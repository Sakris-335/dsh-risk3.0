<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { useAuthStore } from '../../stores/auth'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()

const form = reactive({
  username: '',
  password: ''
})

const loading = ref(false)

async function handleLogin() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }

  loading.value = true

  try {
    await authStore.login({
      username: form.username.trim(),
      password: form.password
    })

    ElMessage.success('登录成功')

    const redirect = route.query.redirect

    router.replace(
      typeof redirect === 'string'
        ? redirect
        : '/'
    )
  } catch (error) {
    ElMessage.error(
      error instanceof Error
        ? error.message
        : '登录失败，请检查账号密码'
    )
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-decoration">
      <div class="decoration-content">
        <div class="login-logo">DSH</div>

        <h1>插件安装组合风险检测系统</h1>

        <p>
          基于依赖版本约束、CSP 可满足性分析与 MUS
          冲突证据提取的插件生态风险检测平台。
        </p>

        <div class="feature-list">
          <div>01 · 插件依赖约束分析</div>
          <div>02 · 多插件组合兼容性检测</div>
          <div>03 · 自动冲突候选与证据追溯</div>
        </div>
      </div>
    </div>

    <div class="login-content">
      <div class="login-card">
        <div class="login-heading">
          <h2>欢迎登录</h2>
          <p>请输入您的系统账号信息</p>
        </div>

        <el-form
          :model="form"
          label-position="top"
          @submit.prevent="handleLogin"
        >
          <el-form-item label="用户名">
            <el-input
              v-model="form.username"
              size="large"
              placeholder="请输入用户名"
              maxlength="50"
              clearable
              @keyup.enter="handleLogin"
            />
          </el-form-item>

          <el-form-item label="密码">
            <el-input
              v-model="form.password"
              size="large"
              type="password"
              placeholder="请输入密码"
              show-password
              maxlength="100"
              @keyup.enter="handleLogin"
            />
          </el-form-item>

          <el-button
            type="primary"
            size="large"
            class="login-button"
            :loading="loading"
            @click="handleLogin"
          >
            登 录
          </el-button>
        </el-form>

        <div class="login-tips">
          <el-icon><InfoFilled /></el-icon>
          <span>
            当前版本采用管理员初始化账号或已创建的发布者账号登录。
          </span>
        </div>

        <div class="login-back">
          <el-button
            text
            @click="router.push('/')"
          >
            返回系统首页
          </el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script lang="ts">
import { InfoFilled } from '@element-plus/icons-vue'

export default {
  components: {
    InfoFilled
  }
}
</script>
