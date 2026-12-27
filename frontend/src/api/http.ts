import axios, {
  type AxiosError,
  type InternalAxiosRequestConfig
} from 'axios'

import { clearToken, getToken } from '../utils/token'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json'
  }
})

// 请求拦截器：自动携带 JWT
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

// 响应拦截器：统一处理 HTTP 错误
http.interceptors.response.use(
  response => response,
  (error: AxiosError<{ message?: string; code?: number }>) => {
    const status = error.response?.status

    if (status === 401) {
      clearToken()

      if (window.location.pathname !== '/login') {
        window.dispatchEvent(new Event('auth:expired'))
      }
    }

    if (status === 403) {
      console.error('当前账号没有执行该操作的权限')
    }

    const message =
      error.response?.data?.message ||
      (error.code === 'ECONNABORTED'
        ? '请求超时，请稍后重试'
        : error.message === 'Network Error'
          ? '无法连接服务器，请检查后端服务'
          : '请求失败，请稍后重试')

    return Promise.reject(
      new Error(message)
    )
  }
)

export default http
