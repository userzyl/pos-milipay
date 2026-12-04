# Staging 落库记录（2026-12-04）

> 授权：Q-15 评审通过；按“先落 staging，正式库另签”执行。
> 目标：`127.0.0.1:3306`（MySQL 8.4.9），本机 staging 实例。
> 凭据：仅存于未跟踪文件 `deploy/config/local/.env.local`；本记录不含账号/密码。

## 1. 落库结果

| schema | 迁移数 | validate | 业务表 | history 表 | 版本 |
|---|---:|---|---:|---:|---|
| platform | 8 | exit 0 | 97 | 1 | v20261204101100 |
| tenant | 4 | exit 0 | 42 | 1 | v20261204100600 |
| summary | 1 | exit 0 | 5 | 1 | v20261204100700 |
| archive | 1（占位） | exit 0 | 0 | 1 | v20261204100100 |
| sandbox | 1（占位） | exit 0 | 0 | 1 | v20261204100100 |

- 逻辑表 132；staging 物理表 144（P/T 同构双份）。
- 首次执行 `flyway:clean + migrate`；已验证 `flyway:validate` 全部通过。
- 迁移明细（版本、脚本、checksum、执行时间、success）：`schema-history.tsv`。
- P0/P1 验证输出：`docs/evidence/staging/ddl-verification.txt`。
- 应用连通：使用 staging 配置启动 `pay-boot`，`/actuator/health` 为 `UP`，5 个数据源全部 `UP`（2026-12-04）。

## 2. 未触碰对象

- 同一实例已有的 `milipay_platform`、`milipay_tenant`、`milipay_summary`、`milipay_archive`、`milipay_sandbox`、`milipay_m20_it` 等 schema **未做任何变更**。
- 本次只创建并使用 `platform/tenant/summary/archive/sandbox` 五个新 schema。

## 3. 回滚点

- 回滚脚本：`db/landing/staging-20261204/rollback.sql`（仅 DROP 本次新建的 5 个 schema）。
- 落库前状态：5 个目标 schema 不存在；回滚即恢复为空。
- 正式库未执行；正式库落库需另行签字，并先做全量备份 + binlog 位点。

## 4. 复跑命令（不含密码）

```bash
set -a && . deploy/config/local/.env.local && set +a
URL="jdbc:mysql://${PAY_DB_HOST}:${PAY_DB_PORT}/<schema>?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"
mvn -N flyway:clean flyway:migrate \
  -Dflyway.url="$URL" -Dflyway.user="$PAY_DB_USER" -Dflyway.password="$PAY_DB_PASSWORD" \
  -Dflyway.locations="filesystem:D:/Projects/pos-milipay/db/flyway/<schema>"
```

## 5. 遗留

- 正式库待签字，未执行。
- `archive/sandbox` 仅占位，无业务表。
- 索引 >5 的 5 张表仍按评审意见待收敛（V8，不得改已执行脚本）。
- staging 实例同时承载其他项目 schema；本次操作已限定在 5 个新 schema 内。
