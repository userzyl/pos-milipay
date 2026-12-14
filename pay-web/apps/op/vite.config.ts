import { appRootOf, createAppViteConfig } from '../../internal/vite-config/src/index.ts'

export default createAppViteConfig({
  appRoot: appRootOf(import.meta.url),
  base: '/admin/',
  port: 5173
})
