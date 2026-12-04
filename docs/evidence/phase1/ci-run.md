# G1 CI 构建证据

> 日期：2026-12-04
> 仓库：https://github.com/userzyl/pos-milipay
> 工作流：`.github/workflows/ci.yml`（GitHub 托管 ubuntu-latest）

## 1. 最终全绿构建

| 项 | 值 |
|---|---|
| Run ID | **47303679776** |
| Commit | `557e441`（fix(ci): exclude .bak doc directories from baseline） |
| 分支 | `main` |
| 触发 | push |
| 结果 | **success**（job `backend`：succeeded，1m 38s） |
| 链接 | https://github.com/userzyl/pos-milipay/actions/runs/47303679776 |

全部步骤 success：

1. Set up job
2. Initialize containers（MySQL 8.0 service）
3. checkout
4. Verify doc baseline（PASS 52/52）
5. setup-java 21
6. Create five schemas
7. Flyway clean + migrate + validate
8. Build and test（92 tests）
9. Rename artifact with commit SHA
10. upload-artifact（pay-boot-<sha>.jar）

## 2. 修复过程（留痕）

| Run | Commit | 问题 | 修复 |
|---|---|---|---|
| 47302320783 | 507f256 | workflow invalid：job 级 `hashFiles()` | 删除占位 frontend job |
| 47302619887 | 0f80678 | 文档基线 CRLF/LF 哈希不一致 | 归一化换行后哈希 |
| 47302799950 | afea271 | 仍失败：`.bak` 目录在 Linux 被隐藏（52 vs 68） | 排除 `.bak-*`，基线重建为 52 份 |
| 47303679776 | 557e441 | 全绿 | — |

## 3. 说明

- 使用 GitHub 托管 Runner，无 self-hosted runner。
- 文档基线最终口径：52 份权威 Markdown；16 份 `.bak-20261204` 备份不计入。
- G1 的 CI 项以此构建号为证据。
