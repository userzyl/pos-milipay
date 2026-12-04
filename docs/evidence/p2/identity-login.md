# P2-01 登录/会话运行证据

> 时间：2026-12-04
> 环境：staging `127.0.0.1:3306` + Memurai 6379（Docker 未启动）
> 账号：staging seed（`db/flyway/platform/V20261204100900__identity_staging_seed.sql`），密码为开发用 `{noop}` 哈希，**仅 staging/local**。

## 1. 登录

```http
POST /v1/auth/login
{"account":"admin","password":"<seed>","entry":"MGMT"}
```

```json
{"code":"0","message":"OK","data":{
  "account_id":"U0001","tenant_id":"0","entry":"MGMT",
  "roles":["ADMIN"],
  "permissions":["finance.settlement.read","gov.config.read","merchant.profile.read","ticket.write","trade.order.read"],
  "data_scope":"PLATFORM","readonly":false
}}
```

- 响应 `Set-Cookie: POS_MGMT_SID=...; Path=/; HttpOnly; SameSite=Lax; Max-Age=1800`；body 不含令牌。

## 2. /me

带 Cookie 请求 `/v1/account/me`：

```json
{"code":"0","data":{
  "account":{"id":"U0001","name":"admin"},
  "tenant":"0","roles":["ADMIN"],
  "permissions":["finance.settlement.read","gov.config.read","merchant.profile.read","ticket.write","trade.order.read"],
  "data_scope":"PLATFORM","entry":"MGMT","readonly":false
}}
```

## 3. refresh

`POST /v1/auth/refresh` 带 Cookie → 200，返回同一账号，Cookie 续期，`user_session` 令牌哈希与过期时间更新。

## 4. logout 与会话撤销

- `POST /v1/auth/logout` → 200，`user_session.revoked_at` 写入。
- 使用登出前的旧 Cookie 再请求 `/v1/account/me` → **401 + `70300005`**，证明服务端会话失效生效，不是仅清前端 Cookie。

## 5. 数据库落点

- `sys_user`：`U0001 / admin / tenant 0 / ACTIVE / token_version 1`
- `tenant_lease`：tenant 0 ACTIVE
- `user_session`：每次登录一行，存 SHA-256 令牌哈希；登出写 `revoked_at/LOGOUT`
- `login_log`：PWD 成功/失败记录

## 6. 未完成

- SMS 发送/登录、首登强制改密、密码修改、view-as 退出审计仍待下一增量。
- 生产账号必须使用 bcrypt 哈希，禁止 `{noop}`；正式库未执行该 seed。
