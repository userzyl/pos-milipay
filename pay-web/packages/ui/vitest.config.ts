import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

/**
 * UI 包单测配置。
 *
 * 组件测试需要 DOM 与 Vue SFC 编译；共享包按源码别名解析（F10 §3.3）。
 */
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@pos-web/shared': fileURLToPath(new URL('../shared/src/index.ts', import.meta.url)),
      '@pos-web/access': fileURLToPath(new URL('../access/src/index.ts', import.meta.url))
    }
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts']
  }
})
