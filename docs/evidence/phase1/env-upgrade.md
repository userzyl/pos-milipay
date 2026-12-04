# 本机环境升级证据（Node 22.13 / Redis 7.x）

> 日期：2026-12-04
> 决策：Q-09/Q-10 已决策，要求升级到基线并保留回滚。

## 1. 升级前

| 组件 | 版本 | 位置 / 方式 |
|---|---|---|
| Node.js | v24.22.2 | `D:\Project-environment\node-v24.22.2-win-x64` |
| pnpm | 11.16.0 | 随 Node 24 目录的 shim |
| Redis | 5.0.14.1 | `D:\Project-environment\redis-5.0.14.1\redis-server.exe`，控制台进程，端口 6379 |

回滚记录：`D:\Project-environment\user-path-backup-20261204.txt`（用户 PATH 原值）；
Redis 回滚命令：
```bat
"D:\Project-environment\redis-5.0.14.1\redis-server.exe" "D:\Project-environment\redis-5.0.14.1\redis.windows.conf"
```
Node 回滚：把用户 PATH 的 `node-v22.13.0-win-x64` 换回 `node-v24.22.2-win-x64`，或直接运行旧目录 `node.exe`。

## 2. 升级后

| 组件 | 版本 | 验证命令 | 结果 |
|---|---|---|---|
| Node.js | **v22.13.0** | `D:\Project-environment\node-v22.13.0-win-x64\node.exe -v` | `v22.13.0` |
| 用户 PATH | Node 22 在首位 | `[Environment]::GetEnvironmentVariable('Path','User')` | 首项 `D:\Project-environment\node-v22.13.0-win-x64` |
| pnpm | 11.16.0 | `PATH=<node22>:$PATH pnpm -v` | `11.16.0` |
| Redis | **7.2.5**（Memurai 4.1.2，API 7.2.5） | `memurai-cli -p 6379 INFO server` | `redis_version:7.2.5`，`tcp_port:6379` |
| Redis 读写 | SET/TTL/DEL | `SET k ok EX 60` / `TTL k` | `OK` / `60` |

## 3. Redis 升级路径与限制

- 官方 Redis 不提供 Windows 服务版；`winget` 安装 Memurai 4.1.2 时 MSI 返回 **1603**（需要管理员/服务安装权限）。
- 采用 MSI 管理式解包到 `D:\Project-environment\memurai-4.1.2`，以控制台方式启动：
  ```bat
  D:\Project-environment\memurai-4.1.2\Memurai\memurai.exe --port 6379 --bind 127.0.0.1 ^
    --dir "D:\Project-environment\memurai-4.1.2\data" --appendonly no --save ""
  ```
- 验证：`redis_version:7.2.5`，SET/TTL/DEL 通过。
- **限制**：Memurai Developer 版禁止生产使用，且 **10 天后自动停机**；未安装为 Windows 服务（需管理员）。
- **生产/长期方案**：Compose `redis:7` 或授权的 Redis 7 服务；本地到期前重启进程。
- Docker 在本机不存在（`docker` 不在 PATH，标准安装目录与服务均无），因此 Compose 未实跑，见 Q-13。

## 4. Docker（已安装，引擎未启动）

- Docker Desktop **4.101.0** 已通过 winget 安装；`docker` CLI 存在（Engine 29.10.1）。
- 启动结果：`com.docker.service` = Stopped；`Start-Service` 被拒绝（需管理员）。
- 后端日志明确：`engine linux/wsl failed to start: checking WSL version ... exit status 1 / CommandTimedOut`；本机 WSL 仍为 `REGDB_E_CLASSNOTREG`。
- 未执行 WSL 安装或重启（按要求只报告）；Compose 六服务未启动，`redis:7` 容器未落地。
- 解除：管理员启动服务 + 修复 WSL2（可能需重启），或使用等价 Docker 主机；之后执行 `docker compose -f deploy/docker/docker-compose.dev.yml up -d`。

## 5. 回归

```text
mvn -B -T 1C clean package      -> BUILD SUCCESS，92 测试
mvn -pl pay-boot flyway:validate -> Successfully validated 5 migrations
启动 local -> /actuator/health UP（5 数据源 UP）
```
