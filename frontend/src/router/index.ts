import {
  createRouter,
  createWebHistory,
  type RouteRecordRaw
} from 'vue-router'

import { useAuthStore } from '../stores/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/auth/LoginView.vue'),
    meta: {
      title: '用户登录',
      guestOnly: true
    }
  },
  {
    path: '/',
    component: () => import('../layouts/AppLayout.vue'),
    children: [
      {
        path: '',
        name: 'Home',
        component: () => import('../views/home/HomeView.vue'),
        meta: { title: '系统首页' }
      },
      {
        path: 'statistics',
        name: 'PublicStatistics',
        component: () => import('../views/statistics/StatisticsView.vue'),
        meta: { title: '生态与算法统计' }
      },
      {
        path: 'plugins',
        name: 'PluginList',
        component: () => import('../views/plugins/PluginListView.vue'),
        meta: { title: '插件检索' }
      },
      {
        path: 'plugins/:id',
        name: 'PluginDetail',
        component: () => import('../views/plugins/PluginDetailView.vue'),
        meta: { title: '插件详情' }
      },
      {
        path: 'compatibility/check',
        name: 'CombinationCheck',
        component: () => import('../views/compatibility/CompatibilityCheckView.vue'),
        meta: {
          title: '组合检查'
        }
      },

      // 必须放在动态 :id 路由之前。
      // 这是浏览器会话中的临时报告，不是数据库记录 ID。
      {
        path: 'compatibility/report/guest',
        name: 'GuestCheckReport',
        component: () => import('../views/compatibility/GuestCheckReportView.vue'),
        meta: {
          title: '访客检查报告'
        }
      },

      // 仅用于登录用户的持久化检查记录。
      {
        path: 'compatibility/report/:id',
        name: 'CheckReport',
        component: () => import('../views/compatibility/CheckReportView.vue'),
        meta: {
          title: '检查报告',
          requiresAuth: true
        }
      },
      {
        path: 'history',
        name: 'CheckHistory',
        component: () => import('../views/compatibility/CheckHistoryView.vue'),
        meta: {
          title: '检查历史',
          requiresAuth: true
        }
      },
      {
        path: 'publisher',
        name: 'PublisherDashboard',
        component: () => import('../views/publisher/PublisherWorkspaceView.vue'),
        meta: {
          title: '发布者工作台',
          requiresAuth: true
        }
      },
      {
        path: 'publisher/plugins',
        name: 'MyPlugins',
        component: () => import('../views/publisher/PublisherWorkspaceView.vue'),
        meta: {
          title: '我的插件',
          requiresAuth: true
        }
      },
      {
        path: 'publisher/versions',
        name: 'PublisherVersions',
        component: () => import('../views/publisher/PublisherWorkspaceView.vue'),
        meta: {
          title: '插件版本管理',
          requiresAuth: true
        }
      },
      {
        path: 'publisher/dependencies',
        name: 'PublisherDependencies',
        component: () => import('../views/publisher/PublisherWorkspaceView.vue'),
        meta: {
          title: '依赖声明管理',
          requiresAuth: true
        }
      },
      {
        path: 'publisher/claims',
        name: 'PublisherClaims',
        component: () => import('../views/publisher/PublisherWorkspaceView.vue'),
        meta: {
          title: '宿主兼容声明',
          requiresAuth: true
        }
      },
      {
        path: 'publisher/relations',
        name: 'PublisherRelations',
        component: () => import('../views/publisher/PublisherWorkspaceView.vue'),
        meta: {
          title: '人工关系管理',
          requiresAuth: true
        }
      },
      {
        path: 'publisher/confirmations',
        name: 'PublisherConfirmations',
        component: () => import('../views/publisher/PublisherConfirmationsPlaceholderView.vue'),
        meta: {
          title: '宿主重新确认',
          requiresAuth: true
        }
      },
      {
        path: 'admin',
        name: 'AdminDashboard',
        component: () => import('../views/admin/AdminWorkspaceView.vue'),
        meta: {
          title: '管理员工作台',
          requiresAuth: true
        }
      },
      {
        path: 'admin/plugins',
        name: 'AdminPlugins',
        component: () => import('../views/admin/AdminPluginsView.vue'),
        meta: {
          title: '管理员插件管理',
          requiresAuth: true
        }
      },
      {
        path: 'admin/analysis',
        name: 'AdminAnalysis',
        component: () => import('../views/admin/AdminAnalysisView.vue'),
        meta: {
          title: '全量分析任务',
          requiresAuth: true
        }
      },
      {
        path: 'admin/conflicts',
        name: 'AdminConflicts',
        component: () => import('../views/admin/AdminConflictsView.vue'),
        meta: {
          title: '冲突候选与MUS证据',
          requiresAuth: true
        }
      },
      {
        path: 'admin/reviews',
        name: 'AdminReviews',
        component: () => import('../views/admin/AdminReviewView.vue'),
        meta: {
          title: '审核中心',
          requiresAuth: true
        }
      },
      {
        path: 'admin/import',
        name: 'AdminImport',
        component: () => import('../views/admin/AdminImportView.vue'),
        meta: {
          title: '元数据导入',
          requiresAuth: true
        }
      },
      {
        path: 'admin/hosts',
        name: 'AdminHosts',
        component: () => import('../views/admin/AdminWorkspaceView.vue'),
        meta: {
          title: '宿主版本管理',
          requiresAuth: true
        }
      },
      {
        path: 'admin/audit',
        name: 'AdminAudit',
        component: () => import('../views/admin/AdminAuditView.vue'),
        meta: {
          title: '操作审计',
          requiresAuth: true
        }
      },
      {
        path: 'admin/users',
        name: 'AdminUsers',
        component: () => import('../views/admin/AdminWorkspaceView.vue'),
        meta: {
          title: '账号管理',
          requiresAuth: true
        }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior() {
    return { top: 0 }
  }
})

router.beforeEach(to => {
  const authStore = useAuthStore()

  if (to.meta.requiresAuth && !authStore.isAuthenticated) {
    return {
      name: 'Login',
      query: {
        redirect: to.fullPath
      }
    }
  }

  if (to.meta.guestOnly && authStore.isAuthenticated) {
    return { name: 'Home' }
  }

  return true
})

export default router