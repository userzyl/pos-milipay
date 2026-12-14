import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

// 仓库根在 pay-web 之上；husky v9 要求从 git root 安装 hooks。
try {
    const gitRoot = execFileSync('git', ['rev-parse', '--show-toplevel'], {
        encoding: 'utf8'
    }).trim()
    const webRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
    const hooksPath = path.relative(gitRoot, path.join(webRoot, '.husky')).replace(/\\/g, '/')
    execFileSync('git', ['config', 'core.hooksPath', hooksPath], { cwd: gitRoot })
    console.log(`husky hooksPath=${hooksPath}`)
} catch (error) {
    // 非 git 环境（打包/CI 浅克隆）不阻断安装。
    console.warn('husky skipped:', error instanceof Error ? error.message : error)
}
