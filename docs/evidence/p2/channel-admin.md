# P2-02 渠道/号源核心切片验收证据

> 环境：Compose MySQL `mili_pay_platform` + Redis 7.4.12；应用 local profile。样例数据验收后已清理。

## 1. 数据层

- 12 张表 PO/Mapper：channel、channel_capability、channel_status_map、category、source、source_capacity、source_scene、source_appid、source_param、source_health、cost_version、channel_maintain_window。
- 生成脚本：`scripts/db/gen-channel-java.mjs`（从已评审 `db/ddl/platform.sql` 生成，字段一一对应）。

## 2. 管理接口

登录平台账号后（Cookie）验证：

| 接口 | 结果 |
|---|---|
| `GET /v1/admin/channel/list` | 200，返回样例渠道 WXPAY |
| `GET /v1/admin/source/list?channel_code=WXPAY` | 200，返回号源 S001 |
| `GET /v1/admin/source/capacity?source_no=S001` | 200，返回单笔/日/月/TPS/预警阈值 |
| `GET /v1/admin/source/scenes?source_no=S001` | 200，返回 NATIVE opened=1 |
| `GET /v1/admin/source/appids?source_no=S001` | 200，返回 wx123/BOUND |
| `GET /v1/admin/source/param?source_no=S001` | 200，仅返回 key_tail，无密钥/证书原文 |
| `GET /v1/admin/source/health` / `cost-versions` | 200，空集合 |
| `POST /v1/admin/source/status` | EFFECTIVE→WARNING 成功（四要素校验通过） |
| `POST /v1/admin/source/reserve` | 首次 1000 分 → true；再预占 200000 分（超 100000 限额）→ false |

## 3. Redis+Lua 容量

- 键：`capacity:S001:yyyyMMdd`；Lua 原子判断 `used+amount>limit`，超限返回 0，不扣减。
- 验收：limit=100000，amount=1000 → true；amount=200000 → false。
- 证据后清理样例数据与 Redis 键。

## 4. 测试

- `SourceStatusRulesTest`：合法/非法状态迁移。
- 全量 **111 个，0 失败**。

## 5. 未完成

- 五页签前端页面（P3-06）与 OpenAPI 字段门禁（P2-14）。
- 成本快照计算、维护窗口阻断在 route 中接入（P2-04）。
- 真实渠道适配器仍为 SPI 骨架，需按 02/15 §11 官方规范接入；sandbox/mock 仅测试层。
