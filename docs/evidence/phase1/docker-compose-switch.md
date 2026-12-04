# Docker/Compose 切换证据（2026-12-04）

> 目标：Docker 引擎可用后，六服务统一走 Compose；Redis 用 `redis:7`；应用本地配置切到容器 MySQL 3307。
> 结果：**六服务全部 healthy；应用五数据源/登录/SMS/改密/view-as 在容器环境通过。**

## 1. 版本

```text
Docker Desktop 4.101.0
Engine 29.10.1 (linux/amd64)
Compose v5.8.1
```

前置修复：`docker-credential-desktop.exe` 未在 PATH，导致拉镜像报 credentials 错误；使用 `C:\Program Files\Docker\Docker\resources\bin` 后正常。

## 2. 服务清单与端口

| 服务 | 镜像 | 端口 | 状态 |
|---|---|---|---|
| mysql | mysql:8.0 | 3307→3306 | healthy |
| redis | redis:7-alpine（7.4.12） | 6379 | healthy |
| rocketmq-namesrv | apache/rocketmq:5.3.1 | 9876 | healthy |
| rocketmq-broker | apache/rocketmq:5.3.1 | 10909/10911 | healthy |
| minio | elestio/minio:latest | 9000/9001 | healthy |
| xxl-job-admin | xuxueli/xxl-job-admin:2.4.1 | 8088→8080 | healthy |

修复项：
- 官方 `minio/minio` 已不可匿名拉取（Docker Hub 无该仓库、quay 401）；改用同源二进制镜像 `elestio/minio`。
- RocketMQ namesrv/broker healthcheck 的 `/dev/tcp` 改 `bash`。
- broker 自定义配置不生效导致启动 NPE；改用镜像默认 `conf/broker.conf` + `brokerIP1/namesrvAddr`，移除 root 属主的 store 命名卷。
- XXL-JOB 缺 `xxl_job` 库：创建库并导入官方 2.4.1 `tables_xxl_job.sql`（8 表）。
- XXL healthcheck 镜像无 wget，改 `bash /dev/tcp`。

## 3. Redis 7 验证

```text
SET milipay:switch ok EX 60 -> OK
TTL milipay:switch -> 60
DEL milipay:switch -> 1
INFO server: redis_version:7.4.12, tcp_port:6379
```

Memurai 已执行 `shutdown nosave` 停止；本机 3307 旧 MySQL 已 `mysqladmin shutdown`，3307 由容器占用。

## 4. 容器 MySQL 与 Flyway

- 容器 `milipay-mysql` 3307，root 空密码（仅本地 dev）。
- 新建 `mili_pay_platform/mili_pay_tenant/mili_pay_summary/mili_pay_archive/mili_pay_sandbox` 五个 schema。
- Flyway：mili_pay_platform 8 个迁移（V1/V2/V4/V5/V6/V8 seed/V9 mobile_hash/V11 tenant_code），mili_pay_tenant 4，mili_pay_summary 1，archive/sandbox 各 1 占位。
- 表数：mili_pay_platform 97 业务表（+history）、mili_pay_tenant 42、mili_pay_summary 5。

## 5. 应用回归

- 启动 profile `local`，数据源指向容器 3307；`/actuator/health` = UP，5 个数据源全 UP。
- `POST /v1/auth/login`（`tenant_code=PLATFORM`/admin）→ 200；缺失 tenant_code → 400；无效 tenant_code → 401。
- SMS mock 链路：send 返回 `dev_code`（仅 `expose-sms-code=true`），sms/login 成功。
- 改密：old/new 修改后旧 Cookie 401、旧密码 401、新密码 200。
- view-as：进入后 `/me` readonly=true、写操作 403（70300009）、退出 200、readonly=false。
- 当前短信为 **mock 链路**，未接真实短信网关；真实资质/网关另立任务。

## 6. 凭证与偏差

- Compose `.env`（MinIO/DB 本地占位）与 `deploy/config/local/*.yml` 均未跟踪。
- staging 3306 仍为独立 MySQL 实例，凭据只在 `.env.local`；正式库未动。
- `redis:7-alpine` 为 7.4.12，满足基线；Memurai 已停用。
