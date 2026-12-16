# 四端前端部署基线（对应 `03-前端技术层/F13`）

> 适用：op `/admin/`、sp `/partner/`、mch `/mch/`、dm `/dm/` 四端静态产物 + `/v1/` 同源反代。
> 本目录是**配置基线**，不是密钥仓：证书、真实域名、上游地址由部署环境注入。

## 1. 文件

| 文件 | 用途 |
|---|---|
| `pay-web.conf` | 生产 server（443 + ssl + http2），部署到 `/etc/nginx/conf.d/pay-web.conf` |
| `pay-web.local.conf` | 仅本地联调（8080、无证书），**禁止用于生产** |
| `snippets/pay-web-locations.conf` | 四端 `try_files`、assets/index.html 缓存、`/v1/` 反代、gzip |
| `snippets/pay-web-security-headers.conf` | 四项安全头 + CSP |

生产/本地共用同一份 locations 片段，避免「联调通过、生产跑的是另一份」。

> **add_header 继承坑（F13 v1.2 修订点）**：Nginx 仅当 location 自身没有任何 `add_header`
> 时才继承上层 `add_header`。`assets/` 与 `index.html` 两个 location 自带 `Cache-Control`，
> 必须重新 `include` 安全头片段，否则这两类响应会丢四项安全头与 CSP。

## 2. 发布目录与软链（F13 §5.1）

```text
/srv/pos-web/
├── releases/
│   ├── admin-20261206120000/     # apps/op/dist 的内容
│   ├── partner-20261206120000/
│   ├── mch-20261206120000/
│   └── dm-20261206120000/
├── admin   -> releases/admin-20261206120000
├── partner -> releases/partner-20261206120000
├── mch     -> releases/mch-20261206120000
└── dm      -> releases/dm-20261206120000
```

发布（每端）：

```bash
TS=$(date +%Y%m%d%H%M%S)
cd /srv/pos-web
mkdir -p releases/admin-$TS
tar -xzf /tmp/op-dist.tar.gz -C releases/admin-$TS
test -f releases/admin-$TS/index.html            # 校验 1：入口存在
test -f releases/admin-$TS/build-meta.json       # 校验 2：构建元数据存在
sha256sum releases/admin-$TS/index.html          # 与构建报告比对
ln -sfn releases/admin-$TS admin.tmp && mv -T admin.tmp admin   # 原子切链
```

回滚（<10 秒，无需 reload，软链切换即时生效）：

```bash
cd /srv/pos-web
ln -sfn releases/admin-<上一时间戳> admin.tmp && mv -T admin.tmp admin
```

> BusyBox 的 `mv` 可能不支持 `-T`；staging 镜像需装 coreutils，或退化为
> `ln -sfn releases/admin-<时间戳> admin`（存在亚秒级窗口，可接受但不推荐）。

## 3. 发布前八项检查（F13 §10）

| # | 检查 | 命令 / 判定 |
|---|---|---|
| 1 | 四端产物齐全、build-meta.json 一致、软链指向新 release | `pnpm run build:report`（本地）；`readlink -f /srv/pos-web/{admin,partner,mch,dm}`；四端 `commit/version` 相同 |
| 2 | 每端 `try_files` 兜底 | `curl -fsS -o /dev/null -w '%{http_code}' https://<域名>/admin/任意深路径` = 200 |
| 3 | index.html 不缓存、assets 长缓存 | `curl -sI .../admin/index.html` 含 `no-store`；`curl -sI .../admin/assets/<真实文件>` 含 `immutable` |
| 4 | `/v1/` 反代正确、超时 ≥ 前端 20s | `curl -fsS https://<域名>/v1/helper/ping` 返回 `pong`；配置 `proxy_read_timeout 25s` |
| 5 | 生产 sourcemap 关闭 | `find apps/*/dist -name '*.map' | wc -l` = 0 |
| 6 | 产物无密钥/内网地址 | `pnpm run build:report` 的「无敏感串」= 0 命中 |
| 7 | 安全头齐全、CSP 不阻断 | `curl -sI` 四头 + CSP 均在；浏览器控制台无 CSP 违规 |
| 8 | 回滚软链可切、上一版本保留 | 回滚演练：切上一 release，刷新深链 <10s 恢复 |

配置静态自查：

```bash
nginx -t -c /etc/nginx/nginx.conf
grep -RnE '^\s*alias\s' deploy/nginx/     # 必须无输出
grep -Rn "base: './'" pay-web/apps        # 必须无输出
```

## 4. 本地联调（P3-13 验证方式）

```bash
# 1) 构建并生成报告
cd pay-web && pnpm -r build && pnpm run build:report

# 2) 起后端（仅验反代，default profile 不连库）
java -jar pay-boot/target/pay-boot.jar --server.port=18080

# 3) 起 nginx 容器
docker run -d --name pos-web-verify -p 18088:8080 nginx:1.27-alpine
docker cp deploy/nginx/snippets pos-web-verify:/etc/nginx/
docker cp deploy/nginx/pay-web.local.conf pos-web-verify:/etc/nginx/conf.d/default.conf
docker exec pos-web-verify nginx -t

# 4) 在容器内铺 releases 与软链（容器内 ln 才是真软链）
#    产物由 docker cp 逐个拷入，再 ln -sfn releases/<前缀>-<TS> <前缀>
docker exec pos-web-verify nginx -s reload

# 5) 冒烟：深链 200、资源 200、gzip、缓存头、安全头、/v1 反代
```

完整实测记录见 `docs/evidence/p3/p3-17-build-deploy.md`。
