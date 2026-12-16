# ADR-0006 保留 `/v1/dm/*` 直连商户接口族

> 状态：已接受（2026-12-06）
> 背景：02/12 §11 原定直连商户共用 `/v1/mch/*`，以令牌接入模式区分；B5 已交付独立 `/v1/dm/*` 控制器。

## 决定

保留 `/v1/dm/*` 作为直连商户独立后台族，与 `/v1/admin`、`/v1/partner`、`/v1/mch` 同属后台接口（BACKEND），需要后台会话令牌与按钮级权限码。

- 数据域：`DIRECT_MERCHANT`；OpenAPI `x-tenant-scope=DIRECT_MERCHANT`。
- 鉴权：HttpOnly 会话令牌 + `@RequirePermission`；权限拦截覆盖四族。
- 与 `/v1/mch` 的边界：直连商户专用页面与动作走 `/v1/dm`；间连商户自助页面继续走 `/v1/mch`。

## 理由

1. 直连商户与间连商户的数据域、页面动作、权限码已分离，共用路径会让令牌模式与页面归属判断耦合。
2. 独立路径便于权限拦截与审计按族统计。

## 后果

- 02/12 §11 增加 `/v1/dm/*` 例外说明。
- `PathFamily` 将 `/v1/dm/` 归入 BACKEND；未登记路径仍 fail-closed。
- B6 契约收口时将 DM 族纳入 OpenAPI 计数与示例，不再要求迁移到 `/v1/mch`。
