# P1 验证证据（2026-12-04）

> 环境：Windows 10.0.26300 / JDK 21.0.13 Temurin / Maven 3.9.16 / MySQL 8.4.9(3307) / Redis 5.0.14.1(6379)

## 1. 构建与测试

命令：

```bash
mvn -B -T 1C clean package
```

结果：`BUILD SUCCESS`，92 个测试，0 失败 0 错误。

| 模块 | Tests run |
|---|---:|
| pay-common | 23 |
| pay-kernel | 28 |
| pay-isolation | 14 |
| pay-boot ArchUnit | 8 |
| pay-boot BootSmokeTest | 6 |
| pay-boot GlobalExceptionHandlerTest | 2 |
| pay-boot HmacTokenServiceTest | 6 |
| pay-boot TokenAuthFilterTest | 5 |

## 2. 启动与五库连通

命令：

```bash
java -jar pay-boot/target/pay-boot.jar --spring.profiles.active=local --management.endpoint.health.show-details=always
```

`GET /actuator/health`：

```json
{"status":"UP","components":{"db":{"status":"UP","components":{
  "archiveDataSource":{"status":"UP","details":{"database":"MySQL","validationQuery":"isValid()"}},
  "platformDataSource":{"status":"UP","details":{"database":"MySQL","validationQuery":"isValid()"}},
  "sandboxDataSource":{"status":"UP","details":{"database":"MySQL","validationQuery":"isValid()"}},
  "summaryDataSource":{"status":"UP","details":{"database":"MySQL","validationQuery":"isValid()"}},
  "tenantDataSource":{"status":"UP","details":{"database":"MySQL","validationQuery":"isValid()"}}
}},"diskSpace":{"status":"UP"},"ping":{"status":"UP"}}}
```

## 3. 统一信封与状态码

```text
GET /v1/helper/ping
{"code":"0","message":"OK","request_id":"req_mx8psvbr_414ne42b9u","data":{"status":"pong"},"trace_id":"tr_mx8psvbr_4i5lcaf3ad"}

GET /v1/account/user  ->  401

POST /v1/pay/unified  {}
{"code":"10100001","message":"appId: 不能为空","request_id":"req_mx8psve2_4xa65fcqui","retryable":false,"action":"NONE","doc_url":"https://docs.milipay.example/errors/10100001","trace_id":"tr_mx8psve2_5dv923ls78"}
```

## 4. OpenAPI 与指标

```text
GET /v3/api-docs          -> 200 (1930 bytes)
GET /actuator/prometheus  -> 含 jvm_memory_used_bytes / http_server_requests 等 39 类指标行
```

## 5. 文档基线

```bash
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/verify-doc-baseline.ps1 -Quiet
# PASS 52/52
# exit 0
```

修复内容：脚本补 UTF-8 BOM；哈希按 CRLF→LF 归一化；排除 `.bak-*` 备份目录；注册表按 52 份权威 Markdown 重建（16 份 `.bak` 不计）。

## 6. Flyway / DDL

- `mvn -pl pay-boot flyway:validate` → `Successfully validated 5 migrations`。
- 5 schema clean+migrate、二次 migrate、validate 全 exit 0；证据 `flyway-verification.md`、`ddl-verification.txt`。

## 7. 未取得证据的项

- CI 全绿：workflow 已定义，未在 GitHub Runner 实跑（Q-16）。
- Compose 六服务 healthy：未执行（本机端口冲突）。
- Prometheus 告警触发：未部署/未演练。
- 23 条隔离的数据库级验证：P4 执行；当前为 SQL 守卫单测。
