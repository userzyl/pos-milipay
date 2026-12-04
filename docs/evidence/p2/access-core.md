# P2-06 pay-access 接入层 证据

> 日期：2026-12-04
> 结论：**核心完成，两个 helper 明确未实现**。已落地共享密钥服务、应用凭据契约、验签过滤器链、QPS/日配额、响应签名、api_log、`POST ping` 与 `sign/verify`；`callback/test`、`fee/estimate` 因 P2-09/P2-07 依赖返回明确“能力未开通”，未伪造。
> 生产 KMS：**未接入**；配置 `pay.crypto.provider=kms` 会在启动时显式失败，不回退开发密钥。

## 1. 决策落地

| 决策 | 实现 |
|---|---|
| D1 shared_crypto | 新增 Maven 模块 `pay-shared/pay-crypto`：`SecretCipher`/`AesGcmSecretCipher`/`KekProvider`；AES-256-GCM + HKDF-SHA256 按租户派生 DEK，租户作 AAD；密文 `v1.<keyId>.<base64url(iv|ct)>`；env KEK 用于 local/dev/test，KMS 占位显式失败 |
| D2 app_credential_api | `pay-contracts/merchant/AppCredentialApi`：应用快照（含 IP 白名单）、`sign`、`verify`、`currentKeyId`；merchant `AppCredentialService` 内部解密，明文不跨模块；access 不直连商户表 |
| D3 log_sign_auth | 过滤器顺序：`AccessLog @Order(1)` → `OpenApiSignatureFilter @Order(2)` → `AuthGuardFilter @Order(3)` → 业务 |

## 2. 文档引用

| 文档/章节 | 用途 |
|---|---|
| `02/12` §2.1/§3.1–§3.5/§9/§11 | Header 三件套、待签串顺序、5 分钟窗、响应签名、429/`reset_at`、六族、helper 环境限制 |
| `02/20` §4.2/§4.4 | app_secret 只写不读、密文+末4位、轮换 7 天、响应签名覆盖 4xx/5xx/429 |
| `02/26` §14 T-95～T-98 | 配额/用量/日志/版本表字段与日配额 UTC+8 口径 |

## 3. 交付

- 数据层：`api_quota`/`quota_usage`/`api_log`/`open_api_version` PO+Mapper；配额行在事务内 `FOR UPDATE` 锁。
- `OpenApiSignatureFilter`：缺头/错签/时间偏移/nonce 重放 401；IP 白名单为空或不匹配 403；配额 429 + `X-RateLimit-*`/`Retry-After`/`reset_at`；依赖故障 503；所有已识别应用响应（含 4xx/429）带 `X-Response-Signature`/`-Alg`/`-Timestamp`/`X-Key-Id`；`GET /v1/helper/ping` 免签免限流。
- `QuotaService`：Redis 秒级固定窗口 QPS + `quota_usage` 自然日原子累加；未配置配额档使用保守默认值；Redis 故障 fail-closed。
- `ApiLogService`：只记元数据，不落正文；写失败不影响响应。
- `HelperController`：`POST ping`（返回 app/key id）、`sign/verify`（仅沙箱，返回规范化串与 valid，不回显密钥）。
- `MerchantEntityService`：禁止通用 CRUD 写 `app_secret`，密钥只能经 `AppCredentialService` 加密写入。

## 4. 测试与运行冒烟

```text
./mvnw -B -T 1C clean package → BUILD SUCCESS
新增：pay-crypto 8、AppCredential 5、access 12（合计见进度表）
```

真实 3306 + Redis 冒烟（临时本地配置，运行后删除；KEK 仅进程环境变量）：

| 场景 | 结果 |
|---|---|
| 正确签名 POST `/v1/helper/ping` | 200；`app_id=APP_SMOKE`、`key_id=AS_SMOKE`；响应签名客户端复算 **valid=true** |
| 同一 nonce 重放 | 401 `10300001` |
| 篡改签名 | 401 `10300001` |
| 时间偏移 6 分钟 | 401 `10300001` |
| IP 白名单 `[]` | 403 `10300002`；恢复后正常 |
| QPS=1 连续请求 | 429 `80500002` |
| 日配额=3 | 第 3 次 429，`data` 含 `quota_type/limit/used/reset_at`，`Retry-After` 有值 |
| `sign/verify` | 200，`valid=true`，返回 canonical |
| `callback/test`、`fee/estimate` | 400 `10200013`，消息明确依赖 P2-09/P2-07 |
| `api_log` | 6 条，含 200/401/429；`quota_usage.used` 与拒绝次数正确 |

冒烟数据已按 `APP_SMOKE/T_SMOKE` 精确清理；未执行 Q-25 seed 清理；KEK/密文未入库仓库。

## 5. 未完成（显式）

| 项 | 状态 | 解除条件 |
|---|---|---|
| 生产 KMS | 未接 | 提供 KMS 凭据与接口后替换 `KmsKekProvider` |
| `callback/test` | 未实现 | P2-09 通知投递 + P2-07 交易事件 |
| `fee/estimate` | 未实现 | P2-07 费率快照/号源查询契约，且 kernel 增加固定费口径 |
| 响应签名单元测试 | 以真实库冒烟覆盖 | 可补 MockMvc 过滤器测试 |
