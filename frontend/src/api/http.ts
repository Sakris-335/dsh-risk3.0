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

// 响应拦截器：保留 HTTP 状态，统一处理错误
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

    const message =
      error.response?.data?.message ||
      (error.code === 'ECONNABORTED'
        ? '请求超时，请稍后重试'
        : error.message === 'Network Error'
          ? '无法连接服务器，请检查后端服务'
          : '请求失败，请稍后重试')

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
