import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

/**
 * 端内页面测试：Vue SFC + jsdom + 共享包源码别名（F10 §3.3）。
 */
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: [
      {
        find: '@pos-web/ui/styles/global.css',
        replacement: fileURLToPath(
          new URL('../../packages/ui/src/styles/global.css', import.meta.url)
        )
      },
      {
        find: '@pos-web/ui',
        replacement: fileURLToPath(new URL('../../packages/ui/src/index.ts', import.meta.url))
      },
      {
        find: '@pos-web/access',
        replacement: fileURLToPath(new URL('../../packages/access/src/index.ts', import.meta.url))
      },
      {
        find: '@pos-web/request',
        replacement: fileURLToPath(new URL('../../packages/request/src/index.ts', import.meta.url))
      },
      {
        find: '@pos-web/shared',
        replacement: fileURLToPath(new URL('../../packages/shared/src/index.ts', import.meta.url))
      },
      { find: '@', replacement: fileURLToPath(new URL('./src', import.meta.url)) }
    ]
  },
  test: {
    environment: 'jsdom',
    setupFiles: [fileURLToPath(new URL('../../packages/ui/src/test/setup.ts', import.meta.url))]
  }
})
