# Staging 应用连通冒烟

> 时间：2026-12-04
> 目标：`127.0.0.1:3306` 的 5 个 staging schema（Flyway 已落库）
> 凭据：从本地未跟踪 env 读取，未写入本文件或日志。

命令（凭据由环境变量注入）：

```bash
set -a && . deploy/config/local/.env.local && set +a
PAY_TOKEN_SECRET=staging-local-secret java -jar pay-boot/target/pay-boot.jar \
  --spring.profiles.active=staging \
  --spring.config.additional-location=file:./deploy/config/local/application-staging.yml \
  --management.endpoint.health.show-details=always
```

结果：

```json
{"status":"UP","components":{"db":{"status":"UP","components":{
  "archiveDataSource":{"status":"UP"},
  "platformDataSource":{"status":"UP"},
  "sandboxDataSource":{"status":"UP"},
  "summaryDataSource":{"status":"UP"},
  "tenantDataSource":{"status":"UP"}
}}}}
```

- `/v1/account/user` 无令牌 → 401。
- 应用使用 staging 连接成功后已停止；未写入业务数据。
