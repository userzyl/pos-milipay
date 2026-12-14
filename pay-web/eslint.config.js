import pluginVue from 'eslint-plugin-vue'
import tseslint from 'typescript-eslint'

/**
 * flat config 基线：只启用 TypeScript 与 Vue 的核心规则。
 * 语义检查交给 vue-tsc；格式交给 Prettier；本文件不承担格式化。
 */
export default tseslint.config(
  {
    ignores: ['**/dist/**', '**/node_modules/**', '**/coverage/**']
  },
  ...tseslint.configs.recommended,
  ...pluginVue.configs['flat/essential'],
  {
    files: ['**/*.vue'],
    languageOptions: {
      parserOptions: {
        parser: tseslint.parser
      }
    }
  }
)
