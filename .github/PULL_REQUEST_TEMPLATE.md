## What

<!-- 本次变更做了什么，对应任务号/需求号 -->

## Why

<!-- 为什么必须改，不改的后果 -->

## Impact

<!-- 影响模块、接口、表、权限、页面；是否有资金/隔离/权限风险 -->

## Verify

<!-- 命令、退出码、关键日志、测试报告、request_id、截图/链接 -->

- [ ] `mvn -B -T 1C clean verify` 通过
- [ ] 新增/修改逻辑有单测，核心领域覆盖达标
- [ ] 文档基线 `scripts/verify-doc-baseline.ps1` 退出 0
- [ ] 错误码/权限码已登记；OpenAPI 已更新
- [ ] 日志有 trace_id，无敏感信息
- [ ] 迁移脚本只增不改，有回滚说明
- [ ] 前端（如涉及）：无 localStorage/sessionStorage 令牌、无 page-schema、base 固定
- [ ] 任务卡状态与证据同批回写

## Refs

<!-- 任务号 / 需求号 / 缺陷号，必填 -->
