import axios, {
  type AxiosError,
  type InternalAxiosRequestConfig
} from 'axios'

import { clearToken, getToken } from '../utils/token'

export class ApiHttpError extends Error {
  readonly status?: number
  readonly code?: number

  constructor(
    message: string,
    status?: number,
    code?: number
  ) {
    super(message)
    this.name = 'ApiHttpError'
    this.status = status
    this.code = code
  }
}

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json'
  }
})

// 请求拦截器：有 token 就携带，没有 token 就按匿名请求发送。
http.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = getToken()

    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }

    return config
  },
  (error: AxiosError) => Promise.reject(error)
)

// 响应拦截器：保留 HTTP 状态，统一处理错误。
http.interceptors.response.use(
  response => response,
  (error: AxiosError<{ message?: string; code?: number }>) => {
    const status = error.response?.status

    if (status === 401) {
      // 401 表示认证失败或 JWT 失效。
      // 清理本地 token，并通知 App.vue 跳转登录页。
      // 绝不在这里删除 Authorization 后重试原请求。
      clearToken()

      if (window.location.pathname !== '/login') {
        window.dispatchEvent(new Event('auth:expired'))
      }
    }

    let fallbackMessage = '请求失败，请稍后重试'

    if (status === 429) {
      fallbackMessage = '匿名组合检查请求过于频繁，请稍后再试。'
    } else if (status === 401) {
      fallbackMessage = '登录状态已失效，请重新登录。'
    } else if (status === 403) {
      fallbackMessage = '当前账号没有执行此操作的权限。'
    } else if (error.code === 'ECONNABORTED') {
      fallbackMessage = '请求超时，请稍后重试'
    } else if (error.message === 'Network Error') {
      fallbackMessage = '无法连接服务器，请检查后端服务'
    }

    const message =
      error.response?.data?.message ||
      fallbackMessage

    return Promise.reject(
      new ApiHttpError(
        message,
        status,
        error.response?.data?.code
      )
    )
  }
)

export default http