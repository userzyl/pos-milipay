# P2 模块 DoD 收口矩阵（2026-12-04）

> 口径：核心完成 = 有表/服务/单测/证据；未完成项必须在本表可见。
> OpenAPI 快照：`docs/openapi/openapi-v1.json`，本地全模块启动生成 **112 paths / 121 operations**。
> 与清单目标 345 路径/388 operation 的差距来自后台/自助页面接口尚未实现，不能写成已达标。

| 模块 | 核心 | 主要未完成 |
|---|---|---|
| P2-01 identity | 登录/会话/改密/view-as/SMS mock | 正式 BCrypt seed（Q-25）、多端联调 |
| P2-02 channel | 12 表、号源管理、ChannelQueryApi | 其余 9 表服务、容量/健康运行任务 |
| P2-03 merchant | 24 表、进件七步、AppCredentialApi、AttributionSnapshotApi | 其余 22 表服务、费率确认书审批 |
| P2-04 route | 3 表、五步决策、确定性加权 | 成本/限额/维护窗口完整规则 |
| P2-05 risk | 规则引擎/名单/等级/AML/保全/取证/协查/处置 | 交易/退款/结算接入、错误码注册 |
| P2-06 access | 密钥服务、验签/配额/响应签名/api_log | 站内信之外 helper 两项、生产 KMS |
| P2-07 trade | 下单/幂等/快照/查询/关单、两家适配器 | 回调收敛、异常池、24h 终态 |
| P2-08 reverse | 退款基数/幂等/冻结/轨迹/查询 | 争议/拒付流程、真实退款 |
| P2-09 notify | Webhook Outbox/退避/死信/频控/退订/站内信 | 邮件/短信、真实端点投递 |
| P2-10 settle | 记账引擎/结算公式/划付双人 | 分账/分润/保证金/发票/接口、真实过账冒烟 |
| P2-11 recon | 匹配/差异/三轮/24h 终态 | 文件解析/价税/调账执行/接口；`recon_summary` 唯一键疑点 |
| P2-12 govern | 串行审批/配置回滚/能力位 | 会签或签/超时升级/SaaS 账单/租户六态/工单告警 |
| P2-13 jobs | 执行记录/分片/重跑纪律 | 38 项执行器/cron/XXL-JOB/看板 |
| P2-14 OpenAPI | 全模块快照 + 对比脚本 | 后台页面 operation 未建，字段门禁未覆盖全部 345 路径 |

## OpenAPI 校验

```text
启动全模块应用后：
node scripts/verify-openapi-snapshot.mjs http://127.0.0.1:8080/v3/api-docs
```

脚本对比 path+method 集合；不一致退出 1。CI 尚未启动应用执行该脚本（需要 DB/KEK），当前为本地门禁。

## 字段门禁现状（2026-12-04）

`node scripts/check-openapi-fields.mjs` 结果：

```text
operations=115 http4xx5xx=0 governanceExtensions=0
```

即 115 个 operation 均未声明 4xx/5xx 响应与 `x-permission-code`/`x-idempotency`/`x-tenant-scope`/`x-audit-action`。门禁脚本已就绪，**尚未接入 CI 阻断**；需逐接口补注解后才能启用。

## 字段门禁结果（2026-12-04 更新）

`OpenApiGovernanceConfig` 按真实路由族补齐统一错误响应与治理扩展：

```text
node scripts/check-openapi-fields.mjs
operations=115 http4xx5xx=115 governanceExtensions=115
```

- 租户域：admin→PLATFORM、partner→SERVICE_PROVIDER、mch→MERCHANT、callback/GET ping→PUBLIC。
- 权限码：下载/后台统一 `INTERNAL`，公开接口 `PUBLIC`（未虚构细分权限码）。
- 幂等：下单/关单/撤销/退款 `REQUIRED`，查询 `NATURAL`，登录/登出/刷新 `SESSION`，其余 `NONE`。
- 审计动作：GET→READ、close→CLOSE、review/approve→APPROVE、其余 POST→CREATE。
- 门禁脚本已通过；接入 CI 阻断需在 CI 启动应用/快照比对后启用。

## CI 门禁（2026-12-04 补充）

- `node scripts/check-openapi-fields.mjs`：静态快照字段门禁，CI 阻断。
- `node scripts/verify-openapi-snapshot.mjs`：CI 启动 `pay-boot`（`deploy/config/ci/application-ci.yml`，MySQL service 空密码、测试 KEK），对比 path+method，缺失/新增即失败。
- 本地实测：`snapshot=115 live=115 missing=0 added=0`，exit 0。

### CI run 47370853869 诊断

- job 145173233530 有 13 个 step success、1 个 failure；失败点在“OpenAPI snapshot compare (start app)”。
- 原因：启动命令漏 `--spring.profiles.active=ci`，`application-ci.yml` 未生效，健康检查等 18080 拿不到 UP。
- 已修复为 `--spring.profiles.active=ci --spring.config.additional-location=file:./deploy/config/ci/`；下次运行确认。

## CI 真实结论（2026-12-05，认证后读取）

- #33=run 47365202117（1bc5b6f）：cancelled；#34=run 47365499856（ba6b7ab）：cancelled。
- #53=47372147184（d463055）：failure，日志显示 `WxCallbackVerifier: wechat apiV3 key and platform public key are required`。
- #59=47376791561（a8bfee6）：failure，同一根因；字段门禁 step 已通过（119/119）。
- 根因：`TradeConfig.readPem` 把内联 APIv3 key 当文件路径，返回 null。已修复（内联值原样返回，file: 才读文件）。
