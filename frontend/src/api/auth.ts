import http from './http'
import type { ApiResponse } from '../types/api'

export interface LoginRequest {
  username: string
  password: string
}

export interface LoginResult {
  accessToken: string
  tokenType: string
  expiresIn: number
}

export async function loginApi(
  request: LoginRequest
): Promise<LoginResult> {
  const response = await http.post<ApiResponse<LoginResult>>(
    '/auth/login',
    request
  )

  return response.data.data
}
