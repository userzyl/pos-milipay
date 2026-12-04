# POS-MiliPay

面向服务商、间连商户、直连商户和平台运营的单体多模块支付中台。平台不触碰客户资金，资金动作由持牌机构执行。

- 施工清单：`POS-MiliPay-从零搭建全流程开发清单-2026-12-04.md`
- 项目规则：`AI-项目规则.md`
- 进度核对：`docs/开发进度核对.md`
- 技术基线：`docs/tech-baseline.md`

## 环境要求

| 组件 | 版本 |
|---|---|
| JDK | 21（Temurin） |
| Maven | 3.9.x（可用 Maven Wrapper） |
| MySQL | 8.0+（本地端口 3307） |
| Redis | 7.x（6379） |

## 本地启动（五条命令）

```bash
# 1. 创建五个 schema（只需一次）
mysql -h127.0.0.1 -P3307 -uroot -e "CREATE DATABASE IF NOT EXISTS mili_pay_platform; CREATE DATABASE IF NOT EXISTS mili_pay_tenant; CREATE DATABASE IF NOT EXISTS mili_pay_summary; CREATE DATABASE IF NOT EXISTS mili_pay_archive; CREATE DATABASE IF NOT EXISTS mili_pay_sandbox;"

# 2. 复制本地配置（该文件不入库）
cp pay-boot/src/main/resources/application-local.yml.example pay-boot/src/main/resources/application-local.yml

# 3. 构建并跑测试
mvn -B -T 1C clean package

# 3.1 迁移 5 个 schema（首次/升级后）
./scripts/db/migrate-local.sh

# 4. 启动（唯一进程，8080）
java -jar pay-boot/target/pay-boot.jar --spring.profiles.active=local

# 5. 健康检查
curl -fsS http://localhost:8080/actuator/health
```

## 已验证的入口

| 入口 | 说明 |
|---|---|
| `GET /actuator/health` | 五库连通后返回 `UP`（默认 standalone 不连库，也返回 `UP`） |
| `GET /actuator/prometheus` | JVM/HTTP/连接池指标 |
| `GET /v1/helper/ping` | 开放 API 唯一免签探活 |
| `GET /v1/account/me` | local/dev/test 的 F15 G2 mock，未确认前不接真接口 |
| `POST /v1/pay/unified` | 交易占位：参数校验统一，未实现返回 503 |
| `GET /v3/api-docs` | springdoc 生成的 OpenAPI |

## 模块结构

```text
pay-boot/                  唯一启动模块（8080）
pay-modules/               12 个业务模块（无启动类）
pay-shared/pay-common/     无业务语义基元
pay-shared/pay-kernel/     金额/费率/分账/限额/六态/状态机纯算法
pay-shared/pay-contracts/  11 个域契约
pay-shared/pay-isolation/  租户上下文、表分类、SQL 谓词校验
pay-shared/pay-adapters/   渠道 SPI + wxpay/alipay/unionpay/dcep 骨架
db/flyway/                 platform/tenant/summary/archive/sandbox
deploy/                    docker/systemd/baota/1panel/nginx/config
```

业务模块之间只允许依赖 `pay-contracts` 的 API 或进程内事件，禁止 import 对方实现/仓储/Mapper，禁止跨模块直连数据库。ArchUnit 门禁已覆盖契约纯净性、kernel 纯净性、boot 反向依赖与包环。

## 当前阶段

**P1/G1 已闭合**：CI run `47303679776` 全绿；132 表 DDL/Flyway 已评审并落 staging；P2-01 密码登录/会话/SMS mock/改密/view-as 已实现，P2-02 开工前核对中。Docker/Compose 六服务已 healthy，Redis 为 `redis:7`。正式库仍需另行签字。逐项状态见 `docs/开发进度核对.md`。
