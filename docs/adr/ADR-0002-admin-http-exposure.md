# ADR-0002 管理族 HTTP 暴露与 Controller 归属

- 状态：已采纳（用户 2026-12-05 确认）
- 关联：审计 02-A6；计划 D-02
- 影响文档：09 §3.0、10 §1.2/§2.1/§3.2、23 §5

## 背景

09 §3.0 与 10 §1.2 原文规定：channel/route/settle/recon/risk/notify 六个模块"不暴露 HTTP，只提供契约"。但 12 §11 已登记 `/v1/admin/risk|settle|recon|govern|notify|job` 族前缀，代码也有 24 个管理 Controller 在 `pay-boot` 装配。

审计判为"文档冲突（需拍板）"。

## 决策

1. **允许管理族 HTTP 暴露**：上表六个模块（以及 channel/job）可在 `/v1/admin/*` 下提供管理接口。
2. **归属按模块**：Controller 类归属各业务模块的 `controller/` 包；过渡期可由 `pay-boot` 聚合装配，映射表不变。
3. **逐接口权限码**：每个 operation 必须登记真实权限码并由 `@RequirePermission` 校验，禁止统一 `INTERNAL`。
4. **跨模块业务调用仍只走契约**：`ChannelQueryApi`/`RouteApi`/`SettleApi`/`ReconApi`/`RiskApi`/`NotifyApi`，模块之间不互发 HTTP。
5. 09 §3.0 与 10 §1.2 的映射表补齐 8 行（channel/route/settle/recon/risk/notify/job，govern 原有）。

## 理由

- 09 §3.0 的本意是"未登记前缀不得上线"和"跨模块不互发 HTTP"，不是禁止管理面存在；原文的"只给契约"与 12 §11 的已登记族前缀自相矛盾。
- 管理面与业务面鉴权模型不同（会话令牌 + 权限码 vs 应用签名），分族暴露可控。
- 不搬迁 Controller 到模块包属于过渡形态，避免一次性大改；归属规则先定，物理搬迁可分期。

## 影响

- 09/10 映射表与 10 §1.2 的否定句已改；新增"过渡期装配"说明。
- W1 F-02 必须落地 `@RequirePermission`；否则本 ADR 等于放开了无鉴权的管理面。

## 风险

- 若权限码未逐接口注册，管理面暴露面扩大。F-02 为前置条件，不允许先暴露后补。
