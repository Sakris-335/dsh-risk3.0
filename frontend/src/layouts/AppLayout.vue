<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { useAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const activeMenu = computed(() => route.path)

const menus = [
  {
    title: '系统概览',
    children: [
      { title: '首页', path: '/' },
      { title: '生态与算法统计', path: '/statistics' },
      { title: '插件检索', path: '/plugins' },
      { title: '组合检查', path: '/compatibility/check' }
    ]
  },
  {
    title: '个人中心',
    children: [
      { title: '检查历史', path: '/history' }
    ]
  },
  {
    title: '发布者工作台',
    children: [
      { title: '工作台概览', path: '/publisher' },
      { title: '我的插件', path: '/publisher/plugins' },
      { title: '版本管理', path: '/publisher/versions' },
      { title: '依赖声明', path: '/publisher/dependencies' },
      { title: '宿主兼容声明', path: '/publisher/claims' },
      { title: '人工关系', path: '/publisher/relations' },
      { title: '宿主重新确认', path: '/publisher/confirmations' }
    ]
  },
  {
    title: '管理员工作台',
    children: [
      { title: '管理概览', path: '/admin' },
      { title: '插件管理', path: '/admin/plugins' },
      { title: '全量分析', path: '/admin/analysis' },
      { title: '冲突候选与MUS', path: '/admin/conflicts' },
      { title: '审核中心', path: '/admin/reviews' },
      { title: '元数据导入', path: '/admin/import' },
      { title: '宿主版本管理', path: '/admin/hosts' },
      { title: '操作审计', path: '/admin/audit' },
      { title: '账号管理', path: '/admin/users' }
    ]
  }
]

function logout() {
  authStore.logout()

  ElMessage.success('已退出登录')

  router.push('/login')
}
</script>

<template>
  <div class="app-layout">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-icon">DSH</div>

        <div class="brand-text">
          <strong>DSH Risk</strong>
          <span>插件组合风险检测</span>
        </div>
      </div>

      <div class="sidebar-content">
        <template
          v-for="group in menus"
          :key="group.title"
        >
          <div class="menu-group-title">
            {{ group.title }}
          </div>

          <el-menu
            :default-active="activeMenu"
            router
            class="sidebar-menu"
          >
            <el-menu-item
              v-for="item in group.children"
              :key="item.path"
              :index="item.path"
            >
              {{ item.title }}
            </el-menu-item>
          </el-menu>
        </template>
      </div>

      <div class="sidebar-footer">
        <span>DSH Risk Detection</span>
        <span>Version 3.0</span>
      </div>
    </aside>

    <main class="main-area">
      <header class="topbar">
        <div class="breadcrumb">
          <span>DSH</span>
          <span class="separator">/</span>
          <strong>{{ route.meta.title || '系统首页' }}</strong>
        </div>

        <div class="topbar-actions">
          <el-tag
            v-if="authStore.isAuthenticated"
            type="success"
            effect="plain"
          >
            已登录
          </el-tag>

          <el-button
            v-if="authStore.isAuthenticated"
            text
            @click="logout"
          >
            退出登录
          </el-button>

          <el-button
            v-else
            type="primary"
            @click="router.push('/login')"
          >
            登录
          </el-button>
        </div>
      </header>

      <section class="page-container">
        <router-view />
      </section>

      <footer class="main-footer">
        DSH 插件安装组合风险检测系统 · 仅分析已登记元数据中的约束关系
      </footer>
    </main>
  </div>
</template>
