<script setup lang="ts">
/**
 * 块面板容器（TASK-2 阶段②）。
 * GrapesJS BlockManager 在初始化时已把块注册进 `#gjs-blocks-panel`，
 * 本组件提供该容器的占位与拖放提示，块的实际渲染/拖放由 GrapesJS 原生处理。
 */
</script>

<template>
  <div class="blocks-panel">
    <div class="bp-tip">从左侧拖入区块到画布，构建报告结构</div>
    <div id="gjs-blocks-panel" class="bp-container" />
  </div>
</template>

<style scoped>
.blocks-panel { height: 100%; display: flex; flex-direction: column; min-height: 0; }
.bp-tip { font-size: 11px; color: #94a3b8; padding: 10px 12px 6px; }
.bp-container { flex: 1; overflow: auto; padding: 0 12px 12px; }
</style>
