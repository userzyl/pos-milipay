# Flyway V1–V7 验证证据

> 日期：2026-12-04
> 数据库：本机 MySQL 8.4.9，端口 3307，root 空密码
> 说明：本机无 Docker，未使用 Compose；使用与 `docker-compose.dev.yml` 同版本的 MySQL 语义验证。

## 1. 命令

```bash
# 生成脚本（确定性输出）
node scripts/db/gen-ddl.mjs

# 每个 schema 空库验证
mvn -N flyway:clean flyway:migrate \
  -Dflyway.url="jdbc:mysql://127.0.0.1:3307/<schema>?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true" \
  -Dflyway.user=root -Dflyway.password= \
  -Dflyway.locations=filesystem:db/flyway/<schema> \
  -Dflyway.createSchemas=true

# 二次 migrate（幂等）
mvn -N flyway:migrate ...（同上）

# 校验
mvn -N flyway:validate ...（同上）
```

## 2. 结果

| schema | clean+migrate | 迁移数 | 二次 migrate | validate | 业务表 | history 行 |
|---|---|---:|---|---|---:|---:|
| platform | exit 0 | 5 | up to date | exit 0 | 97 | 5 |
| tenant | exit 0 | 4 | up to date | exit 0 | 42 | 4 |
| summary | exit 0 | 1 | up to date | exit 0 | 5 | 1 |
| archive | exit 0 | 1（占位） | up to date | exit 0 | 0 | 1 |
| sandbox | exit 0 | 1（占位） | up to date | exit 0 | 0 | 1 |

逻辑表名去重：**132**。
列数：platform 1644 / tenant 689 / summary 71。

## 3. P0/P1 验证

见 `docs/evidence/phase1/ddl-verification.txt`，关键项：

```text
P0-1 pay_order(id,created_at) / account_flow(id,created_at) / recon_detail(id,settle_date)
     api_log(id,requested_at) / rpt_trade_daily(id,stat_date)
P0-2 account_flow uk(tenant_id,flow_no,created_at)
P0-3 recon_detail settle_date DATE；uk(tenant_id,settle_date,detail_no)
P0-4 chargeback_case.status + idx(tenant_id,status,created_at)
     purge_progress.status + idx(tenant_id,status)
P0-5 sp_contract.contract_version / profit_rule.rule_version + version INT
P1   recon_diff.owner nullable；sms_code.tenant_id + uk；webhook_delivery uk(tenant_id,delivery_no)
     settlement_account.account_no_hash + idx
```

## 4. 告警与限制

- Flyway 10.10 提示 MySQL 8.4 未测试（最高支持 8.1）；执行成功，无 SQL 失败。
- 分区只建 `p202612` + `pmax`，未做月度滚动。
- 索引 >5 的 5 张表已登记，待评审收敛。
- **未对正式库执行**；评审通过前不得落库。
