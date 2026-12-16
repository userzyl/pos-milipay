# Docker 真实库验证报告（迁移与约束）

> 目的：用 Docker MySQL 把数据库类改动从 **NOT_RUN** 升级为真实依赖验证（B8 新规）。
> 日期：2026-12-11。

## 1. 环境

| 项 | 值 |
|---|---|
| Docker Engine | 29.10.1（daemon 正常） |
| MySQL 容器 | `milipay-mysql`，`Up 6 days (healthy)` |
| 端口 | `127.0.0.1:3307 -> 3306` |
| MySQL 版本 | 8.0.46 |
| 现有平台库 | `mili_pay_platform`，Flyway 最高版本 **V64**（`20261209100000`） |

## 2. 验证结果

| # | 验证 | 数据库 | 结果 |
|---|---|---|---|
| 1 | 平台库空库全量迁移 V1→V94 | `mili_pay_verify` | **PASS** |
| 2 | 租户库空库全量迁移 v1→v16 | `mili_pay_verify_tenant` | **PASS** |
| 3 | 现有 V64 库克隆后增量升级 V64→V94 | `mili_pay_upgrade` | **PASS**（84 条成功记录） |
| 4 | schema/唯一约束集成测试 | `mili_pay_verify` | **PASS**（`DbSchemaIntegrationTest` 2/2） |

命令（可复现）：

```powershell
# 空库
docker exec milipay-mysql mysql -uroot -e "DROP DATABASE IF EXISTS mili_pay_verify; CREATE DATABASE mili_pay_verify CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
.\mvnw.cmd -B -q "-Dflyway.url=jdbc:mysql://127.0.0.1:3307/mili_pay_verify?allowPublicKeyRetrieval=true" "-Dflyway.user=root" "-Dflyway.password=" "-Dflyway.locations=filesystem:db/flyway/platform" flyway:migrate

# 增量升级（克隆现有 V64）
docker exec milipay-mysql sh -c "mysql -uroot -e 'DROP DATABASE IF EXISTS mili_pay_upgrade; CREATE DATABASE mili_pay_upgrade;' && mysqldump -uroot --single-transaction --routines --triggers mili_pay_platform | mysql -uroot mili_pay_upgrade"
.\mvnw.cmd -B -q "-Dflyway.url=jdbc:mysql://127.0.0.1:3307/mili_pay_upgrade?allowPublicKeyRetrieval=true" ... flyway:migrate

# 约束集成测试
$env:MILIPAY_VERIFY_DB_URL='jdbc:mysql://127.0.0.1:3307/mili_pay_verify?allowPublicKeyRetrieval=true'
.\mvnw.cmd -B -pl pay-boot -am "-Dtest=DbSchemaIntegrationTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

## 3. 发现并修复的真实缺陷

**V74 空库迁移失败**：
- 现象：`Duplicate key name 'idx_2'`。
- 根因：`split_order` 建表已有 `idx_2(tenant_id,status,created_at)`，V74 又新增 `idx_2(tenant_id,reverse_pending)`。
- 影响：只影响"从零部署/灾备重建/新环境"；现有库只到 V64，V74 从未执行。
- 修复：V74 索引名 `idx_2` → `idx_3`（无数据语义变化）。
- 复验：空库迁移与 V64→V94 增量升级均通过。

## 4. 新增测试

`pay-boot/src/test/java/com/pay/milipay/boot/DbSchemaIntegrationTest.java`
- 仅当环境变量 `MILIPAY_VERIFY_DB_URL` 设置时运行，否则 `Assumptions` 跳过（不破坏无 DB 的 CI）。
- 断言：`channel_merchant_mapping` / `channel_auth_request` / `payout_receipt` 存在；`pay_order.attempt_no`、`payout_order.failure_type` 存在。
- 断言：P-D1 `uk_1` 与 `uk_2` 均拒绝重复（真实 MySQL 约束验证，测试数据用 `IT-` 前缀并在用例内清理）。

## 5. 对既有结论的影响

- 此前所有"迁移 NOT_RUN"**升级为 PASS（空库 + 增量升级可执行性）**：V68–V94、v13–v16 均已在真实 MySQL 8.0.46 执行通过。
- 仍 **NOT_RUN/待补**：资金记账业务链路、并发唯一约束（多线程）、权限链、回调落库、渠道沙箱。

## 6. 保留的验证库

| 库 | 用途 |
|---|---|
| `mili_pay_verify` | 空库全量迁移 + 约束集成测试夹具 |
| `mili_pay_verify_tenant` | 租户库迁移夹具 |
| `mili_pay_upgrade` | 增量升级验证夹具 |

需要清理时可直接 `DROP DATABASE`；清理前请确认不再用于复验。

## 7. 回滚

- 代码：V74 索引名改回 `idx_2`（不推荐，会再次导致空库失败）；删除 `DbSchemaIntegrationTest`。
- 数据：三个验证库可直接删除，不影响 `mili_pay_platform` 现有数据。
