<script setup lang="ts">
defineProps<{ title: string; desc?: string }>()
</script>

<template>
  <div class="placeholder">
    <el-empty :description="desc || `${title} · 建设中`">
      <template #image>
        <el-icon :size="64" color="#c9a96e"><Box /></el-icon>
      </template>
      <el-button type="primary" disabled>该模块将在后续分期上线</el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.placeholder {
  display: flex;
  height: 100%;
  align-items: center;
  justify-content: center;
  background: #fff;
  border-radius: 8px;
}
</style>
