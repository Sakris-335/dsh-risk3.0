<template>
  <div class="placeholder-page">
    <el-card shadow="never">
      <h1>宿主新版本重新确认</h1>
      <p>
        此入口用于查看新发布的 DSH 宿主版本所生成的插件重新确认请求。
      </p>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="本入口将在 20.0-F 接入确认请求列表、支持/不支持响应、暂不确认和证据提交。"
      />
      <p class="note">
        后端已有发布者确认请求查询与响应接口。本批暂不实现页面交互，
        避免在发布者工作台阶段重复开发确认流程。
      </p>
    </el-card>
  </div>
</template>

<style scoped>
.placeholder-page h1 {
  margin-top: 0;
  font-size: 24px;
}

.placeholder-page p {
  color: var(--text-secondary);
  line-height: 1.8;
}

.note {
  margin-top: 18px;
  font-size: 13px;
}
</style>
