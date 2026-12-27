<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="placeholder-page">
    <el-result
      icon="info"
      :title="String(route.meta.title || '业务模块')"
      sub-title="该业务模块将在后续开发批次中实现。"
    >
      <template #extra>
        <el-tag type="info">
          20.0 前端开发中
        </el-tag>
      </template>
    </el-result>
  </div>
</template>
