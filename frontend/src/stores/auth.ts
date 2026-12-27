import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import {
  loginApi,
  type LoginRequest
} from '../api/auth'

import {
  clearToken,
  getToken,
  setToken
} from '../utils/token'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(getToken())

  const loading = ref(false)

  const isAuthenticated = computed(
    () => Boolean(token.value)
  )

  async function login(request: LoginRequest): Promise<void> {
    loading.value = true

    try {
      const result = await loginApi(request)

      token.value = result.accessToken

      setToken(result.accessToken)
    } finally {
      loading.value = false
    }
  }

  function logout(): void {
    token.value = null

    clearToken()
  }

  function refreshLocalState(): void {
    token.value = getToken()
  }

  return {
    token,
    loading,
    isAuthenticated,
    login,
    logout,
    refreshLocalState
  }
})
