/** Stylelint 18 + standard 41；Vue 单文件用 postcss-html 解析 <style>。 */
export default {
    extends: ['stylelint-config-standard'],
    rules: {
        // F12 §5.1 允许 BEM 简化式：.block、.block__element、.is-state。
        'selector-class-pattern': '^[a-z][a-z0-9-]*(?:__[a-z0-9-]+)?(?:--[a-z0-9-]+)?$',
        // Vue 3 SFC 的 :deep() / :global() 是合法伪类（替代已废弃的 ::v-deep / /deep/），
        // stylelint-config-standard 的默认伪类白名单未收录，需显式忽略以免误报。
        'selector-pseudo-class-no-unknown': [
            true,
            { ignorePseudoClasses: ['deep', 'global'] }
        ]
    },
    overrides: [
        {
            files: ['**/*.vue'],
            customSyntax: 'postcss-html'
        }
    ],
    ignoreFiles: ['**/dist/**', '**/node_modules/**', '**/coverage/**']
}
