# 02-技术实现层 实现偏差清单（只审计，未改代码）

> 日期：2026-12-05
> 范围：`开发文档-分层版/02-技术实现层` 全部 20 份文档；对照当前 `pay-boot`/`pay-modules`/`pay-shared` 实现。
> 判定：**真偏差**=与强制条款冲突或未实现且影响验收；**文档冲突**=两份文档/清单口径不一致，需用户拍板；**可接受/骨架**=P3/P4 或未到阶段。
> 本轮不动代码；4 个业务口径（结算公式、24h 关闭、路由权重、账单争议）只登记。

## A. 多租户、权限与架构（05/06/09/10）

| 文档→要求 | 当前实现 | 判定 | 建议动作 | 优先级 |
|---|---|---|---|---|
| 05 R4/闸四：A/E 表读写必须显式租户谓词，缺失拒绝，禁止自动补全 | `pay-isolation` 有 `TenantSqlGuard` 与 14 个单测；但 trade/risk/settle 的 MyBatis 查询多为显式 `tenant_id`，未见统一闸四拦截 | 真偏差（未验证覆盖） | 增加 Mapper 级租户谓词扫描/ArchUnit，跑 23 条隔离回归 | P0 |
| 05 R1：平台行用 `0`；唯一例外 `callback_record` 允许空 | `callback_record` PO 用 `tenantId`，回调服务在找不到订单时写空/回填；无每日巡检 | 真偏差（巡检缺失） | 补空租户巡检任务与告警 | P1 |
| 06 §2：数据域四值、令牌七项；权限码一码一接口/按钮 | `AuthGuardFilter` 校验令牌/会话/dataScope；Controller 仅 `requirePlatform()`，无 `x-permission-code` 实际校验，OpenAPI 权限码统一 `INTERNAL` | 真偏差 | 接入权限码注册表并逐接口校验 | P0 |
| 06 §3：改密/停用/降权 token_version+1；刷新不扩权 | 已实现（P2-01 证据） | 符合 | 保持 | — |
| 06 §4：代操作/只看模式；资金划付与调账禁止代操作 | `ViewAsState` 只读；无代操作申请/审批/双字段日志 | 真偏差（未实现） | P2-12 补代操作 | P1 |
| 09 §1.2/10 §1.2：channel/route/settle/recon/risk/notify 不暴露 HTTP，只给契约 | 已暴露 `/v1/admin/risk|settle|recon|govern|notify|job` 大量管理接口（Controller 在 boot） | **文档冲突**（清单 P2-05/10/11/12 要求管理族） | 需拍板：管理接口归属（boot 聚合 vs 模块 Controller） | 待拍板 |
| 10 §2.1：共享库在根目录、契约 11 子模块 | 实际 `pay-shared/` 单 `pay-contracts`，另有 `pay-crypto` | 真偏差（结构） | 骨架决定后统一迁移或更新文档 | P2 |
| 10 §3：模块七层 controller/service/impl/domain/repository/mapper | 多数模块只有 service/entity/mapper；0 个模块内 Controller，24 个在 boot | 真偏差（结构） | 骨架决定：补层或修订基线 | P1 |
| 10 §5.5：kernel 只依赖 common，纯算法 | `pay-kernel` 符合；但 `pay-crypto` 新增未登记 | 偏差（新增未登记） | 更新文档或合并入 common | P2 |
| 23 §5：实体后缀 DO、禁止 DO 直出前端 | 实体后缀 PO，Controller 直接返回 PO | 真偏差 | 增加 VO 映射 | P1 |
| 23 §4.6：时间只用注入时钟 | 编号生成大量 `System.currentTimeMillis()` | 真偏差（可测试性） | 统一 IdGenerator/Clock | P2 |
| 23 §13：CI 必须有 task-sync job | `ci.yml` 无 task-sync | 真偏差 | 按实际清单文件名落地或登记豁免 | P1 |

## B. API 契约、错误码与 OpenAPI（12/13）

| 文档→要求 | 当前实现 | 判定 | 建议动作 | 优先级 |
|---|---|---|---|---|
| 12 §3：待签串固定、5 分钟窗、nonce 防重放、白名单空即拒 | 已实现并有真实通道探测；Redis 不可用 fail-closed | 符合 | 保持 | — |
| 12 §3.4：响应签名覆盖 4xx/5xx/429，唯一例外 GET ping | 过滤器包装响应签名；`/v1/callback` 不在开放族 | 基本符合 | 补错误路径单测 | P2 |
| 12 §4：幂等返回首次快照、同键异参 `10200008` | trade/reverse 已实现 | 符合 | 保持 | — |
| 12 §9：429 带 limit/used/reset_at、UTC+8 重置 | QuotaService 已实现 | 符合 | 保持 | — |
| 12 §11：未登记 operation 不得上线；x-* 必须真实 | 已补 121 个 operation 的 x-*；`x-permission-code` 全部 `INTERNAL/PUBLIC`，未逐码注册 | 部分偏差 | 逐接口注册真实权限码 | P1 |
| 13：错误码 82 个、同码单义、doc_url 可查 | `CommonErrorCode` 只覆盖部分；新增码有的未进 02/13 | 真偏差 | 补注册并生成 doc_url 页面 | P1 |
| 13：状态机非法转移必须抛领域异常 | 已用 BizException/10500002 | 符合 | 保持 | — |

## C. 数据库与迁移（14/26/27）

| 文档→要求 | 当前实现 | 判定 | 建议动作 | 优先级 |
|---|---|---|---|---|
| 14：Flyway 只增不改、validate fail-closed | 5 schema V1–V11 已 migrate/validate；CI 跑迁移 | 符合 | 保持 | — |
| 14：轨迹表只增不改；A/E 唯一键含 tenant_id | 轨迹表代码只 insert；部分表唯一键存在已知疑点 | 部分偏差 | 逐表核对 26/14 | P1 |
| 26 T-96：`recon_summary` 唯一键 `uk_2(tenant_id)`/`uk_3(mch_no)` | 实际 DDL 如此，限制多商户汇总 | **文档/DDL 冲突** | DDL 评审确认，不擅改 | 待拍板 |
| 27 DS-08：禁止 `SELECT *` | Mapper 多用 `selectList` 无显式列，MyBatis-Plus 生成全列 | 真偏差 | 改显式列或接受 MyBatis-Plus 例外并登记 | P2 |
| 27：A/E 读写必须带租户谓词 | 同上 A 组闸四未统一 | 真偏差 | 同 A 组 | P0 |
| 26：132 逻辑表落地 | 迁移已落地；部分表仅 PO/Mapper 无服务 | 部分完成 | 按模块补服务 | P1 |

## D. 渠道、路由（15/16）

| 文档→要求 | 当前实现 | 判定 | 建议动作 | 优先级 |
|---|---|---|---|---|
| 15 §2：具名 DTO、queryRefund/parseCallback/fetchReconFile/mapError | `ChannelAdapter` 只返回 `ChannelState`；回调/对账文件在独立类 | 真偏差 | 按官方 SPI 重构适配器 | P1 |
| 15 §3/§6.1：能力位强类型、注册校验 | `Set<String>`，无启动校验 | 真偏差 | 改 `Capability` 枚举+注册表 | P1 |
| 15 §5：金额三校验、未知不判失败 | 适配器未做三校验 | 真偏差 | 在适配器/主链补 | P1 |
| 15 §8：超时/重试分级 | 仅固定超时 | 真偏差 | 按表实现 | P1 |
| 15 §10：对账文件由适配器拉取解析 | 通用 CSV 服务 | 真偏差 | 移入适配器或登记偏离 | P1 |
| 16 §4：权重加权随机，禁轮询/序号 | `RouteSelector` 按 requestKey 哈希加权，同一请求确定性 | **待确认**（是否为可接受伪随机） | 拍板；若严格随机则改 | 待拍板 |
| 16 §3：三层限额取严+Redis 预占+fail-closed | 路由未接限额预占；仅有容量预占服务 | 真偏差 | 接入路由前置 | P0 |
| 16 §5：成本版本校验属路由五步 | 成本版本移到 AttributionSnapshotApi | 偏差 | 确认归属并补路由校验 | P1 |

## E. 资金、结算、对账（17T/18T/07-6）

| 文档→要求 | 当前实现 | 判定 | 建议动作 | 优先级 |
|---|---|---|---|---|
| 17T §4.1.1：account_code 只能取 15 个科目 | `LedgerService` 接受任意 account_code | **真偏差（P0）** | 加科目白名单 | P0 |
| 17T §6：结算=毛−手续费−退款−已分账−罚没/抵扣 | 当前=毛−手续费−退款−调账−争议冻结−欠款抵扣 | **文档冲突（待拍板）** | 用户拍板公式 | 待拍板 |
| 17T §8：划付四校核+不同角色组+in_transit | 仅金额/状态/复核人不同且非创建人 | 真偏差 | 补四校核/角色组/in_transit | P0 |
| 17T §11：四恒等式每日校验 | 仅过账时 balance 恒等式 | 真偏差 | 补日终校验任务 | P1 |
| 18T §4/§6：owner 为空不得关闭；24h 只到 RESOLVED+IGNORED/REGISTERED | `autoCloseExpired` 把 owner 空差异直接置 CLOSED | **真偏差（P0）** | 按文档修（等用户确认？此项非四大口径，建议修） | P0 |
| 18T §3：八类差异、两级匹配、唯一归类 | 仅 6 类，无重复/时间差异、无 Level2 归类 | 真偏差 | 补齐分类 | P1 |
| 07-6 §3.2：结算前三校验 | 结算未接三校验 | 真偏差 | 接 recon/价税/恒等 | P0 |
| 07-6 §3.3：划付四校核、未知转人工 | 部分 | 真偏差 | 同 17T 划付 | P0 |
| 07-6 §3.5：发票作废仅未交付当月 | 无该限制 | 真偏差 | 补状态校验 | P1 |
| 07-7 §4.4：账单争议出调整单、不改原账单 | `voidBill` 把原账单置 VOID | **待拍板** | 用户确认 | 待拍板 |

## F. 安全、配置、测试、运维（20/24/21/22/25）

| 文档→要求 | 当前实现 | 判定 | 建议动作 | 优先级 |
|---|---|---|---|---|
| 20：bcrypt/argon2，禁 {noop} | staging seed 为 `{noop}`（Q-25），正式库未清理 | 真偏差（已知 Q-25） | 上线窗口替换 | P0 |
| 20：密钥只写不读、末4位、7天轮换 | crypto/AppCredentialApi 已实现；轮换流程未完整 | 部分符合 | 补轮换审批 | P1 |
| 20：回调 HTTPS+域名白名单+禁内网 SSRF | 通知投递允许 `http`（仅测试开关）；无域名白名单/内网拦截 | 真偏差 | 生产默认 https+黑名单 | P1 |
| 24 §1：四层配置继承+本地缓存+source_scope | ConfigService 扁平存取，无继承/缓存/source | 真偏差 | 重构或登记简化 | P1 |
| 24 §3：变更审批/灰度/双跑/留痕字段 | 有 config_version/回滚；无审批/灰度/双跑 | 真偏差 | 补治理流程 | P1 |
| 21：核心覆盖≥90%、整体≥70%、Z1–Z14 每 PR | 无 JaCoCo 门禁、无 Z 用例集 | 真偏差 | 接 JaCoCo+Z 测试 | P0 |
| 22：沙箱与生产物理隔离、密钥不同源 | 沙箱仅 schema 隔离，同实例同账号（3306） | 真偏差（环境限制） | 独立实例或登记风险 | P1 |
| 22：四形态验收单/回滚 30 分钟 | Compose 六服务 healthy；无 systemd/宝塔/1Panel 验收 | 骨架未做 | P4 补 | P2 |
| 25：38 项任务+XXL-JOB 分片+重跑 | 38 登记/cron 校验/分片计划/T-21 执行器；无 XXL-JOB、其余 37 执行器 | 真偏差 | 接 XXL-JOB+执行器 | P1 |
| 10/03：前端 pay-web 五端 | 无 `pay-web`、无前端代码，Node v24.22.2 | 骨架未做 | P3 启动 | P2 |

## 结论摘要

- **必须先修（P0，非四大口径）**：17T 科目白名单、18T 24h 关闭语义、16 限额预占、06 权限码校验、05 租户闸四覆盖、07-6 结算前三校验、21 覆盖率门禁、Q-25 `{noop}`。
- **待用户拍板**：结算公式（17T vs 清单）、路由权重随机性、账单争议 VOID、管理接口是否允许 HTTP、recon_summary 唯一键。
- **结构类**：共享库/契约目录、七层分层、Controller 位置、DO/VO，需骨架决策。
- **骨架未做**：前端 pay-web、XXL-JOB/37 执行器、四形态部署、NFR 压测。

## G. 21/22/23/24/25/26/27 补充核对（三批通读后）

| 文档→要求 | 当前实现 | 判定 | 建议 |
|---|---|---|---|
| 21 Z1–Z14 每 PR 必跑；行覆盖整体≥70/核心≥90 | 无 JaCoCo 门禁、无 Z 用例集；仅 288 个单测 | 真偏差 P0 | 接 JaCoCo + 建 Z1–Z14 |
| 21 时钟注入，24h/7天场景禁 sleep | 告警/巡检用 `LocalDateTime.now()`，未注入 Clock | 真偏差 P1 | 引入 Clock |
| 22 沙箱与生产物理隔离（库/号源/密钥） | 仅 schema 隔离，同实例同账号（3306） | 真偏差 P0 | 独立实例或风险登记 |
| 22 就绪检查含 DB/Redis/MQ + 迁移校验 | health 有 db；MQ 未接；迁移不随启动 | 部分偏差 | 接 MQ/启动校验 |
| 23 提交五段/PR≤400 行/资金双人评审 | 提交消息未强制五段；无 PR 评审记录 | 真偏差 P1 | 落 commitlint/hook + PR 模板 |
| 23 task-sync：改代码必须同批改任务清单 | CI 无 task-sync job | 真偏差 P1 | 按项目清单文件名落地 |
| 23 DO 禁直出前端 | Controller 直接返回 PO | 真偏差 P1 | 加 VO |
| 23 审计只走 AuditLogger，ERROR 仅需人介入 | 使用 SLF4J AUDIT；无 AuditLogger 封装 | 部分偏差 | 封装审计入口 |
| 24 四层解析/本地缓存/source_scope/资金配置零缓存 | 扁平 ConfigService，无缓存/source | 真偏差 P1 | 重构或登记简化 |
| 24 变更七步/灰度/双跑/11 字段留痕 | 有 config_version/回滚；缺审批/灰度/双跑 | 真偏差 P1 | 补治理流程 |
| 25 38 项任务+XXL-JOB 分片+同租户同分片 | 有登记/cron/分片计划/T-21 执行器；无 XXL-JOB | 真偏差 P1 | 接 XXL-JOB + 其余执行器 |
| 25 T-07 恒等式每 30 分钟、T-08 价税阻断结算 | 有恒等式过账校验/价税服务；无定时任务与结算阻断 | 真偏差 P1 | 接任务与结算前置 |
| 26 C1–C8 校验进 CI | 无 C1–C8 脚本/CI | 真偏差 P1 | 补校验脚本 |
| 26 recon_diff owner 空不得关闭 | 已登记冲突，代码 autoClose 仍会关闭 | 真偏差 P0 | 同 18T |
| 27 禁 SELECT * / UPDATE 必带 tenant_id / 乐观锁 0 行冲突 | MyBatis-Plus 生成全列；多处 updateById 无 version CAS | 真偏差 P1 | SQL 审计 + 乐观锁插件 |
| 27 资金表禁 INSERT IGNORE/ON DUPLICATE | 代码无该写法；幂等表用唯一键异常 | 基本符合 | 保持 |
