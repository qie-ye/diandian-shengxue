import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// TASK-P1A：Vue3+Vite+TS 工程基座
// dev 代理：前端 5173 → 引擎 8081（/api/admin、/api/report、/editor、/actuator）
export default defineConfig({
  plugins: [vue()],
  // 相对路径产物，可拷入 report-engine 静态目录任意前缀下（vite 8：base 是顶层项）
  base: '/admin/',
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  build: {
    outDir: '../src/main/resources/static/admin',
    emptyOutDir: true,
    // monaco-editor 全量同步导入会触发 Rollup 内联合并，导致构建期 Zone OOM；
    // 强制拆为独立 chunk，避免主 chunk 膨胀
    rollupOptions: {
      output: {
        manualChunks: (id) => {
          if (id.includes('node_modules/monaco-editor/') || id.includes('node_modules\\monaco-editor\\')) return 'monaco'
        },
      },
    },
    chunkSizeWarningLimit: 1500,
  },
  server: {
    port: 5173,
    proxy: {
      '/api/admin': { target: 'http://localhost:8081', changeOrigin: true },
      '/api/report': { target: 'http://localhost:8081', changeOrigin: true },
      '/editor': { target: 'http://localhost:8081', changeOrigin: true },
      '/actuator': { target: 'http://localhost:8081', changeOrigin: true },
    },
  },
})
