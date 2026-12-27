<script setup lang="ts">
import { onBeforeUnmount, onMounted } from 'vue'
import { useRouter } from 'vue-router'

import { useAuthStore } from './stores/auth'

const router = useRouter()
const authStore = useAuthStore()

function handleAuthExpired() {
  authStore.logout()

  router.replace({
    name: 'Login',
    query: {
      redirect: router.currentRoute.value.fullPath
    }
  })
}

onMounted(() => {
  window.addEventListener(
    'auth:expired',
    handleAuthExpired
  )
})

onBeforeUnmount(() => {
  window.removeEventListener(
    'auth:expired',
    handleAuthExpired
  )
})
</script>

<template>
  <router-view />
</template>
