/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** 接口基地址，同源部署固定为 `/`；只能放非敏感值。 */
  readonly VITE_API_BASE?: string
  /** 页面标题后缀。 */
  readonly VITE_APP_TITLE?: string
  /** 本地 dev 代理目标，仅 dev server 读取。 */
  readonly VITE_PROXY_TARGET?: string
  /** fixtures 开关：'false'/'0' 关闭；生产构建强制关闭，见 api/fixtures/runtime.ts。 */
  readonly VITE_USE_FIXTURES?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<object, object, unknown>
  export default component
}
