import { execFileSync } from 'node:child_process'
import { readFileSync, writeFileSync } from 'node:fs'
import { basename, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import vue from '@vitejs/plugin-vue'
import type { Plugin, UserConfig } from 'vite'

/** 构建提交号：优先环境变量（CI 注入），否则取当前仓库 HEAD；无 git 时记 unknown。 */
function resolveCommit(appRoot: string): string {
  if (process.env.GIT_COMMIT) return process.env.GIT_COMMIT
  try {
    return execFileSync('git', ['rev-parse', 'HEAD'], {
      cwd: appRoot,
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
      windowsHide: true
    }).trim()
  } catch {
    return 'unknown'
  }
}

/** 项目版本取 pay-web 根 package.json，四端保持一致（清单 §5.4「build-meta.json 一致」）。 */
function resolveVersion(appRoot: string): string {
  try {
    const rootPkg = JSON.parse(readFileSync(resolve(appRoot, '../../package.json'), 'utf8')) as {
      version?: string
    }
    return rootPkg.version ?? '0.0.0'
  } catch {
    return '0.0.0'
  }
}

/**
 * 构建元数据（P3-13 / 清单 §5.4）：每个 dist 产出 build-meta.json。
 *
 * 字段固定为 app / base / version / commit / built_at / sourcemap——发布校验据此
 * 比对四端一致性与制品可追溯性（App 与 base 按端天然不同）。
 */
function buildMetaPlugin(appRoot: string, base: string): Plugin {
  return {
    name: 'pos-web:build-meta',
    apply: 'build',
    closeBundle(): void {
      const meta = {
        app: basename(appRoot),
        base,
        version: resolveVersion(appRoot),
        commit: resolveCommit(appRoot),
        built_at: process.env.BUILD_TIME ?? new Date().toISOString(),
        sourcemap: process.env.VITE_SOURCEMAP === 'true',
        node: process.version
      }
      writeFileSync(
        resolve(appRoot, 'dist/build-meta.json'),
        `${JSON.stringify(meta, null, 2)}\n`,
        'utf8'
      )
    }
  }
}

export interface AppViteOptions {
  /** 应用根目录（apps/<端>），别名必须基于它解析，不能基于本配置文件位置。 */
  appRoot: string
  /** 部署前缀，必须是绝对路径且以 / 结尾，如 /admin/。 */
  base: string
  /** 本地开发端口：op 5173 / sp 5174 / mch 5175 / dm 5176。 */
  port: number
}

/**
 * 创建四端共用的 Vite 配置。
 *
 * 约束：
 * - base 由端固定，禁止 './'（深链刷新会 404 白屏，F10 §5.2）。
 * - 共享包从源码消费（F10 §3.3），因此别名按 appRoot 解析到 packages/<name>/src。
 * - `@pos-web/ui/styles/global.css` 必须排在 `@pos-web/ui` 之前，避免被前缀匹配吃掉。
 */
export function createAppViteConfig(options: AppViteOptions): UserConfig {
  const { appRoot, base, port } = options
  const packageSrc = (name: string): string => resolve(appRoot, `../../packages/${name}/src`)

  return {
    base,
    plugins: [vue(), buildMetaPlugin(appRoot, base)],
    resolve: {
      alias: [
        {
          find: '@pos-web/ui/styles/global.css',
          replacement: packageSrc('ui') + '/styles/global.css'
        },
        { find: '@pos-web/ui', replacement: packageSrc('ui') + '/index.ts' },
        { find: '@pos-web/access', replacement: packageSrc('access') + '/index.ts' },
        { find: '@pos-web/request', replacement: packageSrc('request') + '/index.ts' },
        { find: '@pos-web/shared', replacement: packageSrc('shared') + '/index.ts' },
        { find: '@', replacement: resolve(appRoot, 'src') }
      ]
    },
    server: {
      port,
      strictPort: true,
      proxy: {
        '/v1': {
          target: process.env.VITE_PROXY_TARGET ?? 'http://127.0.0.1:8080',
          changeOrigin: true
        }
      }
    },
    build: {
      outDir: resolve(appRoot, 'dist'),
      emptyOutDir: true,
      sourcemap: process.env.VITE_SOURCEMAP === 'true',
      // F13 §8.2：CSP `script-src 'self'` 不得内联；关闭 modulepreload polyfill 内联脚本，
      // 目标浏览器已原生支持 modulepreload。
      modulePreload: { polyfill: false },
      rollupOptions: {
        output: {
          // Rolldown/Vite 8 只支持函数式 manualChunks（F10 §2.4.1）。
          manualChunks(id: string): string | undefined {
            if (!id.includes('node_modules')) return undefined
            if (id.includes('/vue/') || id.includes('vue-router') || id.includes('pinia'))
              return 'vue'
            if (id.includes('antdv-next') || id.includes('/@v-c/') || id.includes('/dayjs/'))
              return 'antdv'
            return 'vendor'
          }
        }
      }
    }
  }
}

/** 应用 vite.config.ts 中获取自身根目录，避免依赖 process.cwd()。 */
export function appRootOf(configUrl: string): string {
  return fileURLToPath(new URL('.', configUrl))
}
