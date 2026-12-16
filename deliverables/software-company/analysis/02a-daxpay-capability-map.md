# dax-pay 能力地图（现状盘点）

> 盘点人：架构师 高见远（Gao） · 阶段：第一阶段「现状盘点」 · 产出供后续「四类差异归类 + 方案评估」使用
> 盘点对象：`D:\Projects\dax-pay`（Dromara DaxPay Open，`4.0.0-beta11`）
> 对齐基准：`D:\Projects\pos-milipay\开发文档-分层版\产品业务功能需求.md`（3621 行，21 个一级章节）
> 盘点方式：只读源码 / SQL / 配置文档；**未运行程序、未修改任何文件**

---

## 0. 盘点口径与判定标准

### 0.1 证据优先级

`源码实现（.java）> 建表脚本（table.sql）> 配置与部署文档（_doc、application-*.yml）> README 宣传描述`

凡 README 与源码不一致处，**以源码为准并在 §5 记录差异线索**。凡源码未找到的，明确写「未在源码中找到」，不做推断。

### 0.2 四档判定标准

| 标注 | 判定口径 |
|---|---|
| **已有完整实现** | 有领域 Service + 状态机/策略 + 持久化表 + 对外端点（Controller/API），且源码中有明确编排逻辑 |
| **部分实现** | 有部分实体/Service/端点，但缺少基准要求的关键环节（如规则引擎、审批、终态处置），或源码注释显式声明高级能力属商业版 |
| **仅配置/模型** | 仅有枚举、配置表、实体或 DTO，缺少完整业务编排与对外端点 |
| **未见实现** | 在源码与 SQL 中均未找到对应实现或表；只在注释/宣传中出现的，仍归此档 |

### 0.3 路径缩写（下文表格使用，均为相对 `D:\Projects\dax-pay` 根目录）

| 缩写 | 完整前缀 |
|---|---|
| `PC/` | `daxpay-payment/daxpay-payment-core/src/main/java/cn/daxpay/open/payment/` |
| `PU/` | `daxpay-payment/daxpay-payment-unipay/src/main/java/cn/daxpay/open/payment/unipay/` |
| `PA/` | `daxpay-payment/daxpay-payment-admin/src/main/java/cn/daxpay/open/payment/admin/` |
| `PM/` | `daxpay-payment/daxpay-payment-merchant/src/main/java/cn/daxpay/open/payment/merchant/` |
| `PAA/` | `daxpay-payment/daxpay-payment-app-admin/src/main/java/cn/daxpay/open/payment/app/admin/` |
| `PAM/` | `daxpay-payment/daxpay-payment-app-merchant/src/main/java/cn/daxpay/open/payment/app/merchant/` |
| `PE/` | `daxpay-payment/daxpay-payment-elf/src/main/java/cn/daxpay/open/payment/elf/` |
| `PL-*` | `daxpay-platform/daxpay-platform-{core,common,capability,service}/.../cn/daxpay/open/platform/` |
| `CH/` | `daxpay-channel/daxpay-channel-{x}/src/main/java/cn/daxpay/open/channel/{x}/` |
| `DV/` | `daxpay-device/daxpay-device-core/src/main/java/cn/daxpay/open/device/` |
| `PR/` | `daxpay-plugin/daxpay-plugin-risk/src/main/java/cn/daxpay/open/plugin/risk/` |
| `PY/` | `daxpay-plugin/daxpay-plugin-easypay/src/main/java/cn/daxpay/open/plugin/easypay/` |
| `SQL` | `_config/sql/table.sql` |

### 0.4 与基准清单的对齐规则（重要）

产品经理的 `01-requirement-baseline.md` 已落盘，采用 `BR-001…BR-nnn` 连续编号，明确要求「架构师逐条判定不得脱离本清单编号」。本能力地图遵守以下口径：

1. **不做项豁免**：基准清单声明「标注为不做 / 边界外 / 预留 / P2 / 不适用 / 未实现的条目，不得判为 dax-pay 缺失」。因此本文 §2.7 / §3.x 中凡对应 `BR-016`、`BR-017`（不做资金托管、备付金、平台钱包、可提现余额、跨机构清算、跨币种）、`BR-032`（数字人民币 P2 后置）、`BR-049`（合单支付预留数据模型）、`BR-083`（T3 私有化本期只登记形态）、`BR-117`（"删"以停用替代，不得判缺陷）的，均标记为「基准边界」而非缺失，下一阶段归类时必须排除。
2. **四档 ↔ RTM 四值映射**：本地图「已有完整实现」≈ 基准 RTM「已实现」；「部分实现」≈「部分」；「仅配置/模型」≈「部分（有表无接口 / 有模型无编排）」；「未见实现」≈「待实现」。基准 RTM 要求「文档+代码+权限码审计+验收用例四项齐」才算已实现，本地图为静态源码盘点，**未校验验收用例**，故「已有完整实现」是上限判定，QA 阶段可下调。
3. **清单完整性**：截至本次盘点，基准清单仅含 BR-001～BR-124（第一～三章），文末 `<!-- APPEND-MARKER -->` 表明仍在追加；第四～二十章尚未落盘。本文业务域划分依据基准原文档 21 章标题，已落盘部分已做编号对齐（见 §7）；待清单补全后需对 BR-125 及后续条目做增量比对。（**更新说明**：本条为阶段一时点记录；经 QA 复核，基准清单 `01-requirement-baseline.md` 现已补全至 BR-001～BR-526、21 章全覆盖，且文末已无 `APPEND-MARKER`，本条描述的历史缺口已消除。）
4. **两个体系严格区分（防混淆，极重要）**：基准文档 §3.14 RTM 中出现的 `IdentityAdminController.java`、`MerchantAdminController.java`、`/v1/admin/...` 等代码入口，以及「九大管理功能全为部分」「无商户级停用接口」「SaaS 三项符合性结论」「AUD-01～18 状态」等，均是 **pos-milipay 自身代码库**（`D:\Projects\pos-milipay\pay-modules\`）的现状与文档自述，**不是 dax-pay 的代码或现状**。本能力地图只盘点 `D:\Projects\dax-pay`。§7 中凡标注「文档自身声明」的行，仅作为「文档是否可直接用于开发」的评估材料，严禁当作 dax-pay 的实现证据或差异结论。

---

## 1. 技术栈与模块骨架

### 1.1 技术栈（证据：`pom.xml`、`README.md`、`_doc/DEPLOYMENT.md`）

| 项 | 实际值 | 证据 |
|---|---|---|
| 构建 | Maven 多模块，父 POM `spring-boot-starter-parent:4.1.2` | `pom.xml:7-15` |
| 版本 | `cn.daxpay.open:daxpay:4.0.0-beta11` | `pom.xml:13-15` |
| JDK | 25 | `pom.xml:41` |
| ORM | MyBatis-Plus 3.5.18.1 + mybatis-plus-join 1.5.9 | `pom.xml:51-52` |
| 认证 | Sa-Token 1.46.0 | `pom.xml:56` |
| 数据库 | PostgreSQL（时间字段 `timestamp(6) with time zone`） | `README.md:101`、`_config/sql/README.md:114` |
| 缓存/锁 | Redis 7+，lock4j 2.2.7，ShedLock 6.10.0 | `README.md:102`、`pom.xml:53-54` |
| 消息 | Apache Artemis 2.57.0（客户端与运维面板 broker 对齐） | `pom.xml:63-64` |
| 安全库 | BouncyCastle 1.86、Hutool 5.8.48、MapStruct 1.6.3 | `pom.xml:46-49` |
| 其他 | OpenTelemetry 内置、IP2Region 3.3.7、springdoc 3.2.0 | `README.md:104`、`pom.xml:59,47` |

### 1.2 顶层模块（证据：`pom.xml:30-39`）

`daxpay-platform` / `daxpay-payment` / `daxpay-channel` / `daxpay-device` / `daxpay-plugin` / `daxpay-start` / `daxpay-demo`

### 1.3 分层结构与依赖方向

```
daxpay-platform-core（契约/枚举/错误码/注解/SPI 接口）
  ↑
daxpay-platform-common（common-config / common-json / common-redis / common-artemis / common-mybatis-plus / common-i18n / common-spring / common-request-context / common-swagger / common-excel / common-translate）
  ↑
daxpay-platform-capability（capability-auth / -cache / -audit-log / -file / -nonce / -sensitive-word / -social / -wechat / -alipay / -douyin）
  ↑
daxpay-payment-core（领域内核）  ←→  daxpay-channel-*（通道适配器）  ←→  daxpay-device-core
  ↑
daxpay-payment-{unipay,admin,merchant,app-admin,app-merchant,elf}（各端 API）
  ↑
daxpay-plugin-{risk,easypay}（SPI 插件） / daxpay-demo / daxpay-start（启动装配）
```

关键架构模式：**主应用编排 + 通道子应用对接**（`README.md:53-62`）。
- 编排层不含第三方 SDK，负责通道声明、路由、策略编排、配置 CRUD、回调组装。
- 对接层通过 `@HttpExchange` 声明式客户端调用，链路全程 AES-GCM 加密；证据：`PL-common-spring/.../channel/ChannelRestClientSupport.java:27-58`（`createClient()` 强制装配 `ChannelTransportEncryptInterceptor`，key 非法直接失败）。
- 源码中 37 个 `daxpay-channel-*` 子模块已存在（Glob 枚举），远超 README 只列出的 4 个（alipay/wechat/ums/douyin），详见 §5.1。

### 1.4 各端 API 模块（证据：Controller 清单 Glob）

| 模块 | 定位 | Controller 覆盖（部分示例） |
|---|---|---|
| `daxpay-payment-unipay` | 对外统一开放 API + 客户端网关 | `PU/trade/controller/UniTradeController.java`、`UniGatewayPayController`、`UniQueryController`、`UniSyncController`、`UniAllocController`、`UniTransferController`；`PU/client/controller/{GatewayClientController,QrCodeClientController,OpenAuthController,WxVerifyGatewayController}` |
| `daxpay-payment-admin` | 运营端（Web） | `PA/controller/` 下 dashboard / develop / device / masterdata / merchant / trade / wx / douyin / check 共 50+ Controller |
| `daxpay-payment-merchant` | 商户端（Web） | `PM/controller/` 下 channel / config / dashboard / device / gateway / info / store / system / trade / wx 等 |
| `daxpay-payment-app-admin` | 运营小程序后端 | `PAA/controller/` 下与 admin 对称的端点（含 `AppAdminPayRiskSecurityConfigController`） |
| `daxpay-payment-app-merchant` | 商户小程序后端 | `PAM/controller/` 下与 merchant 对称的端点（含 `AppMerchantGatewayCashierController`） |
| `daxpay-payment-elf` | 收款精灵（PC 旁挂） | `PE/controller/cashier/ElfCashierController.java`、`PE/controller/order/ElfOrderController.java`（仅 2 个 Controller） |

> 小程序前端为商业扩展包，后端 API 已在开源仓库（README:46、源码 Controller 佐证）。

---

## 2. dax-pay 已有实体清单（SQL 全量提取）

`_config/sql/table.sql` 实际 **168 张表**（Grep `^CREATE TABLE public\.` 计数 = 168；`_config/sql/README.md:55,86` 自检口径同为 168），全部有 `COMMENT ON TABLE`。主键全部雪花 `ASSIGN_ID`，无序列（README:89）。

### 2.1 商户与身份域

| 表名 | 注释 / 说明 |
|---|---|
| `mch_info` | 商户信息表（核心主体） |
| `mch_app_info` | 商户应用信息（对应基准「应用/密钥」） |
| `mch_credential` | 商户对接配置（开放 API 密钥） |
| `mch_store_info` | 商户门店 |
| `mch_user` | 商户用户关联 |
| `mch_channel_merchant` | 通道商户信息（号源级商户号绑定） |
| `mch_notice_task` / `mch_notice_record` | 商户出站通知任务 / 发送记录 |
| `mch_wx_domain_verify` | 商户微信域名验证文件 |
| `base_user_protocol` / `_item` / `_version` | 用户协议主表/条款/版本 |
| `base_province` / `base_city` / `base_area` / `base_street` | 省/市/县区/街道 |
| `iam_*`（15 张） | `iam_perm_code`、`iam_perm_menu`、`iam_role`、`iam_role_code`、`iam_role_menu`、`iam_user_info`、`iam_user_expand_info`、`iam_user_role`、`iam_user_password_security`、`iam_user_password_history`、`iam_user_two_factor`、`iam_user_passkey`、`iam_user_social`、`iam_social_login_config`、`iam_user_dashboard_preference`、`iam_mail_template` |
| `starter_audit_login_log` / `starter_audit_operate_log` / `starter_audit_unipay_log` | 登录 / 操作 / 开放接口审计日志 |

### 2.2 支付主数据、路由与配置

| 表名 | 注释 |
|---|---|
| `pay_md_provider` / `pay_md_provider_method` | 支付渠道 / 渠道与方式关联 |
| `pay_md_method` / `pay_md_capability` | 支付方式 / 支付能力主数据 |
| `pay_md_product` / `pay_md_product_capability` / `pay_md_product_config` | 支付产品 / 产品能力关联 / 产品配置（含环境 activeEnv） |
| `pay_md_channel` | 支付通道 |
| `pay_route_strategy` / `pay_route_basic_config` / `pay_route_scene_config` | 路由策略 / 基础模式配置 / 场景模式配置 |
| `pay_gateway_order` / `pay_gateway_pay_config` / `pay_gateway_cashier_item` / `pay_gateway_pay_client_env` | 网关支付业务单 / 支付配置 / 收银台支付项 / 客户端环境配置 |
| `pay_platform_mobile_app` | 平台级移动端应用配置 |
| `system_platform_config` / `system_platform_encrypt_config` | 系统平台统一配置 / 加密配置 |
| `system_dict` / `system_dict_item` / `system_sensitive_word` / `system_sensitive_word_hit` | 字典 / 字典项 / 敏感词库 / 命中记录 |
| `notify_message` / `notify_notice` / `notify_notice_read` / `notify_mail_record` | 个人消息 / 公告 / 已读 / 邮件记录 |
| `starter_platform_file_record` | 平台文件记录 |

### 2.3 交易、资金与逆向

| 表名 | 注释 |
|---|---|
| `pay_trade` | 资金交易凭证（含 `refundable_balance` 可退金额字段） |
| `pay_normal_order` | 普通支付业务单容器 |
| `pay_refund_order` | 退款订单 |
| `pay_close_record` / `pay_sync_record` / `pay_callback_record` | 关闭 / 同步 / 通道入站回调记录 |
| `pay_abnormal_order` | 异常订单 |
| `pay_fund_flow` | 资金流水表（注释：只增不改，对账与资金报表底表） |
| `pay_alloc_order` / `pay_alloc_detail` | 分账订单 / 分账明细 |
| `pay_transfer_trade` | 转账资金凭证 |
| `pay_transfer_order_alipay` / `_wechat` / `_douyin` | 各通道转账单 |

### 2.4 设备与终端

`device_virtual`（虚拟设备）、`device_qr_code`（支付码牌）、`device_terminal`（商户终端）、`device_channel_terminal`（通道终端台账）、`device_terminal_channel_bind`（终端与通道终端多对多绑定）、`device_mch_app_config`（商户应用设备联动配置）

### 2.5 风控与插件

`pay_blacklist`（支付黑名单）、`pay_risk_hit`（支付风险命中记录）、`easy_pay_config` / `easy_pay_credential` / `easy_pay_key_config` / `easy_pay_order` / `easy_pay_refund_order`（易支付插件 5 表）

### 2.6 通道凭证与子商户（按通道族）

| 通道族 | 表 |
|---|---|
| 微信 | `wx_platform_app`、`wx_platform_app_capability`、`wx_mch_app`、`wx_channel_app_capability`、`wechat_direct_key_config`、`wechat_direct_channel_merchant`、`wechat_isv_key_config`、`wechat_isv_channel_merchant`、`wechat_direct_alloc_receiver`、`wechat_isv_alloc_receiver`、`wechat_transfer_config` |
| 支付宝 | `alipay_direct_app`、`alipay_direct_app_capability`、`alipay_direct_app_key_config`、`alipay_direct_channel_merchant`、`alipay_isv_app`、`alipay_isv_app_key_config`、`alipay_isv_channel_merchant`、`alipay_direct_alloc_receiver`、`alipay_isv_alloc_receiver`、`alipay_transfer_config`、`alipay_transfer_scene_config` |
| 抖音 | `dy_platform_app`、`dy_platform_app_capability`、`dy_mch_app`、`dy_channel_app_capability`、`douyin_direct_key_config`、`douyin_direct_channel_merchant`、`douyin_direct_alloc_receiver`、`douyin_transfer_config` |
| 银联/云闪付 | `ums_direct_key_config`、`union_key_config` |
| 聚合类（商业版移植骨架） | `adapay_direct_key_config`、`baofu_direct_key_config`、`cpcn_direct_key_config`、`dougong_isv_*`、`duolabao_direct_key_config`、`epaylinks_direct_key_config`、`fubei_direct_key_config`、`fuyou_direct_key_config`、`fuyou_isv_*`、`fuyou_rsa_key_config`、`helipay_key_config`、`hkrt_isv_*`、`hmpay_isv_*`、`jee_pay_key_config`、`jlpay_direct_key_config`、`kuaiqian_direct_key_config`、`lakala_isv_*`、`leshua_isv_*`、`llianpay_direct_key_config`、`long_pay_direct_key_config`、`sand_direct_key_config`、`sheng_*`、`shouqianba_direct_key_config`、`stripe_*`、`umfpay_direct_key_config`、`vbill_isv_*`、`xingyi_direct_key_config`、`yeepay_direct_key_config`、`yisheng_direct_key_config`、`yizhifubj_direct_key_config`、`youzan_direct_key_config`、`ysep_key_config` |
| Mock | `mock_isv_info`、`mock_isv_channel_merchant`、`mock_gateway_credential`、`mock_pay_credential`、`mock_alloc_receiver` |

### 2.7 SQL 中未出现的实体（须区分「基准边界」与「真实缺失」）

| 基准对象 | SQL 结果 | 基准编号与归类提示 |
|---|---|---|
| 服务商主体（公司层、结算账户、代理、分润） | **未见**（无 `agent_*` / 分润表；`_config/sql/README.md:95,115` 明确裁剪） | BR-005/007/010/052/059 属基准要求 → 真实差异候选；但 BR-011「不得生成可支配余额」是边界，不是缺失 |
| 进件单 / KYC-KYB 材料 | **未见**（无 `pay_onb_*`） | BR-028（阻塞依赖：进件/授权能力）→ 真实差异候选；BR-117「删以停用替代」不适用此项 |
| 商户余额账本 / 账户 | **未见**（仅 `pay_trade.refundable_balance`） | **基准边界**：BR-002「资金不进平台账户」、BR-011「不得为第二层生成可支配余额」、BR-016「不做平台钱包/可提现余额」→ **不得判缺失** |
| 结算单 / 账单 / 提现 / 保证金 | **未见** | 部分为基准边界（BR-016/017 不做资金托管、跨机构清算）；但 BR-004/023/063 要求的「结算单」语义仍属差异候选，需逐条区分 |
| 跨币种 / 数字人民币账户 | 枚举有 `ECNY_QR`，无业务表 | **基准边界**：BR-017「不做跨币种」、BR-032「数币 P2 首发不含」→ 不得判缺失 |
| 对账单 / 差异池 / 调账单 | **未见**（"对账"仅见字段注释与排障说明，§3.8） | BR-018⑦/BR-046 要求逐笔对账 → 真实差异候选 |
| 规则引擎 / 风控策略配置 | **未见**（仅 `pay_blacklist` + `pay_risk_hit`） | BR-043/风控章尚未落盘，待补全后判定 |
| 费率 / 限额 / 费用快照与版本 | **未见**（README:95,115 明确裁剪） | BR-012/013/014/015 明确要求且为 P0 → 真实差异候选（高优先级） |
| 审批单 / 工单 / 套餐 / 计量计费 | **未见** | BR-031/047/BR-100（互斥与审批）部分属流程要求 → 差异候选；套餐计费需待第十四章清单落盘 |
| 白标/域名配置 | 仅 `mch_wx_domain_verify` + `PlatformUrlConfigController` | **基准边界**：BR-089～BR-092 白标为 P2，BR-092「渠道回调永不用租户域」为硬约束 → 不按 P2 白标判缺失 |

---

## 3. 分业务域能力地图（按基准需求章节对齐）

### 3.1 渠道与号源（基准第四章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 支付渠道（Provider）枚举与目录 | **已有完整实现** | `PL-core/.../enums/pay/channel/PayProviderEnum.java`、`pay_md_provider`、`pay_md_provider_method` | 聚合/微信/支付宝/银联/Visa/万事达/抖音/数字人民币 8 类 |
| 支付方式（Method）目录 | **已有完整实现** | `PayMethodEnum.java`（23 种）、`pay_md_method`、`PC/masterdata/service/channel/PayChannelService.java` | 扫码/JSAPI/H5/APP/付款码/收银台等，每码绑定唯一 Provider |
| 支付能力（Capability）目录 | **已有完整实现** | `PayCapabilityEnum.java`（27 种）、`pay_md_capability`、`pay_md_product_capability` | 能力与方式无类型级绑定，独立发版契约 |
| 支付产品配置与环境切换 | **已有完整实现** | `PC/masterdata/service/product/{PayProductService,PayProductCapabilityService}.java`、`pay_md_product_config`、`PayEnvConfigController`（PA/PM） | 含 `active_env` 沙箱/生产切换；路由期强校验环境一致性 |
| 通道商户（号源）绑定与凭证装配 | **已有完整实现** | `PC/merchant/service/channel/ChannelMerchantService.java`、`pay_md_channel`、`mch_channel_merchant`、`CH/{alipay,wechat,douyin}/.../service/{direct,isv}/...ConfigAssembler.java` | 按通道族区分直连/ISV 凭证；`sandbox` 创建时固化 |
| 通道适配器模式 | **已有完整实现** | `PC/strategy/product/AbsProductStrategy.java`、`PC/strategy/pay/AbsNormalPayStrategy.java`、`PC/strategy/PaymentStrategyFactory.java`、`CH/{x}/strategy/...` | 策略按 `productCode` 索引，Spring 单例 + `ConcurrentHashMap` 懒加载（O(1)） |
| 37 个通道适配器模块 | **已有完整实现（源码存在）** | `daxpay-channel/pom.xml` 及 37 个子模块 pom；典型 `CH/adapay/{client,config,strategy,service,controller,entity}/...` | 每个模块具备 Client + Config + Strategy + Service + Controller + 配置表；生产可用性需运行验证 |
| 通道授权 / 应用绑定 | **已有完整实现** | `PC/auth/{UnifiedAuthService,platform/*AuthProvider}.java`、`PC/{wx,douyin}/service/...AppService.java`、`wx_mch_app`/`dy_mch_app`/`wx_platform_app` 等 | 支持支付宝、微信 MP、抖音 H5 授权提供方 |
| 号源级凭证加密 | **已有完整实现** | `PL-common-config/.../encrypt/SecureAesGcmEncryptor.java`、`PL-common-mybatis-plus/.../handler/encrypt/DataEncryptTypeHandler.java` | 字段级 AES-GCM 透明加解密 |
| 商户微信域名验证 | **已有完整实现** | `PC/merchant/service/wxverify/WxDomainVerifyService.java`、`mch_wx_domain_verify` | — |
| 限额三层取严 / 费率配置 | **未见实现** | SQL 无相关表；`_config/sql/README.md:95,115` 明确裁剪 | 错误码残留 `AMOUNT_EXCEED_LIMIT=20060`（`DaxPayErrorCode.java:55`） |
| 号源迁移与换绑 / 停用顺序 / 退出预案 | **未见实现** | 未见 Service/Controller/表 | `ChannelMerchantCleanupStrategy` 仅做配置清理，非生命周期治理 |

### 3.2 服务商与分润（基准第五章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 通道级 ISV 服务商配置 | **已有完整实现** | `wechat_isv_*`、`alipay_isv_*`、`hkrt_isv_*`、`lakala_isv_*`、`leshua_isv_*`、`fuyou_isv_*`、`vbill_isv_*`、`sheng_isv_*`、`dougong_isv_*`、`hmpay_isv_*` 等表 + 对应 Controller | 这是**支付通道 ISV 子商户**语义，不是平台服务商主体 |
| 平台服务商主体（公司层五块） | **未见实现** | SQL 无 `agent_*` / 服务商主体表；无相关 Controller | README:45「服务商模式」指通道 ISV，与基准「服务商主体」不同层 |
| 结算账户验真 / 变更审批 | **未见实现** | 未在源码中找到 | — |
| 代理与分润 / 分润配置 | **未见实现** | 无分润表/Service | 分账（`pay_alloc_*`）≠ 平台分润 |
| 服务商停用与清退 | **未见实现** | 未在源码中找到 | — |

### 3.3 商户与进件（基准第六章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 商户主体 CRUD / 注册 | **已有完整实现** | `PC/merchant/service/info/{MerchantInfoService,MerchantUserAdminService}.java`、`mch_info`、`mch_user`、`MerchantRegisterParam`、PA/PM/PAA/PAM 四端 MerchantController | — |
| 门店管理 | **已有完整实现** | `PC/merchant/service/store/MchStoreInfoService.java`、`mch_store_info`、四端 `*StoreInfoController` | — |
| 商户应用与密钥 | **已有完整实现** | `PC/merchant/service/appinfo/MchAppInfoService.java`、`PC/merchant/service/config/MerchantCredentialService.java`、`mch_app_info`、`mch_credential` | 含开发态签名/授权辅助接口 |
| 商户用户与角色 | **已有完整实现** | `PC/merchant/service/user/{MerchantUserService,MerchantUserAdminService}.java`、`mch_user`、`MchUserRoleController` | — |
| 入驻方式自动判定 / KYC-KYB / 进件七步 / 自助进件六项 / 防重四要素 / 变更四类 | **未见实现** | 无 `pay_onb_*` 表，无 Onboarding Service/Controller；`_config/sql/README.md:95,115` 明确裁剪 | 模拟通道可"模拟进件"属配套商业包（README:154），非本仓能力 |
| 商户注销与清退 | **部分实现** | `PC/strategy/merchant/ChannelMerchantCleanupStrategy.java`、`DV/support/MerchantDeleteDeviceHookImpl.java` | 仅通道配置与设备关联清理，无主体注销工作流 |
| 商户资质与材料管理 | **未见实现** | 无材料/证照表 | — |

### 3.4 直连商户（基准第七章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 直连通道商户创建与配置 | **已有完整实现** | `CH/alipay/controller/direct/*`、`CH/wechat/controller/direct/*`、`mch_channel_merchant`、`*_direct_key_config` 各表 | 按通道族提供直连/ISV 两套 Controller |
| 直连商户独立管理域 | **未见实现** | 未见「直连商户」独立主体/页面/表 | 直连商户在 dax-pay 中是通道商户配置，不是独立商户类型 |

### 3.5 路由与流量（基准第八章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 路由策略（基础/场景两模式） | **已有完整实现** | `PC/route/service/runtime/PayRouteService.java`、`PC/route/entity/{basic,scene,strategy}/*.java`、`pay_route_strategy`/`_basic_config`/`_scene_config` | `resolve()` 唯一运行时入口：直指定 + 跟随路由两条路径 |
| 路由可用性预检 | **已有完整实现** | `PayRouteService.tryResolveRoute()/tryResolveDirect()`、`GatewayPayConfigResolveService` | 收银台支付项可用性探测，与运行时同口径 |
| 产品启停 / 通道商户启停 / 环境一致性校验 | **已有完整实现** | `PayRouteService.validateProductEnabled()` / `validateChannelMchEnvMatch()` | fail-closed，错误码 `channelMchEnvMismatch` |
| 五步顺序 / 四分因无可用号源 / 降级可解释 | **部分实现** | 有 `RouteHit` + 明确错误码（`strategyNotFound`/`noMatch`/`productDisabled`/`channelMchEnvMismatch`）；未见「五步顺序」编排与四分因结构化诊断 | 仅为路由解析，非基准定义的流量治理 |
| 限额 / 权重 / 灰度流量 | **未见实现** | 未在源码中找到 | — |

### 3.6 交易与逆向（基准第九章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 普通支付下单 | **已有完整实现** | `PC/trade/runtime/service/pay/normal/NormalPayService.java`、`PC/trade/runtime/service/pay/common/PayUniHandleService.java`、`PU/trade/controller/UniTradeController.java#pay`（`POST /unipay/pay`） | — |
| 网关支付 / 聚合收银台 | **已有完整实现** | `PC/trade/runtime/service/pay/gateway/{AggregatePayService,CashierPayService,GatewayPayHandleService}.java`、`PU/trade/controller/UniGatewayPayController.java`、`pay_gateway_*` 4 表 | — |
| 退款（全额/部分） | **已有完整实现** | `PC/trade/runtime/service/refund/{RefundService,RefundSettleService,RefundSyncService}.java`、`PC/strategy/refund/AbsRefundStrategy.java`、`UniTradeController#refund`、`pay_refund_order` | 预占可退余额 + 分布式锁防超退（`TradeLockKeys#refundTrade`） |
| 关单 / 撤销 / 超时关单 | **已有完整实现** | `PC/trade/runtime/service/close/{PayCloseService,GatewayTimeoutService}.java`、`PC/strategy/pay/AbsPayCloseStrategy.java`、`UniTradeController#close`、`pay_close_record` | — |
| 支付结果查询 | **已有完整实现** | `PC/trade/runtime/service/query/PayResultQueryService.java`、`PC/trade/runtime/service/pay/gateway/GatewayOrderQueryService.java`、`UniQueryController.java` | — |
| 通道回调（入站） | **已有完整实现** | `PC/trade/runtime/service/callback/{PayCallbackService,RefundCallbackService}.java`、`PC/trade/record/service/PayCallbackRecordService.java`、`CH/{x}/controller/callback/*CallbackController.java`、`pay_callback_record` | 重复回调保护、非终态不结算 |
| 主动同步 / 补单 | **已有完整实现** | `PC/trade/runtime/service/sync/{PaySyncService,TradeSyncService}.java`、`PC/strategy/sync/AbsSyncPayOrderStrategy.java`、`UniSyncController.java`、`pay_sync_record` | — |
| 资金交易状态机 | **已有完整实现** | `PC/trade/runtime/statemachine/PayTradeTransition.java`（FORWARD/REVERSE 双向守卫 + `assertLegal` + CAS `allowedFrom`）、`AllocTransition.java`、`TransferTransition.java` | INIT→PROCESSING→SUCCESS/FAIL/CLOSE/CANCEL，终态经人工确认可纠正为 SUCCESS |
| 分账 | **已有完整实现** | `PC/trade/alloc/runtime/service/{AllocStartService,AllocAssistService,AllocCallbackService,AllocSyncService,AllocFinishService,AllocCapabilityService}.java`、`PC/strategy/alloc/AbsAllocStrategy.java`、`UniAllocController.java`、`pay_alloc_order`/`pay_alloc_detail` | 五阶段编排完整 |
| 转账 | **已有完整实现** | `PC/trade/transfer/runtime/service/{TransferStartService,TransferCallbackService,TransferSyncService,TransferCloseService,TransferConfirmUrlService}.java`、`PC/strategy/transfer/AbsTransferStrategy.java`、`UniTransferController.java`、`pay_transfer_*` 4 表 | — |
| 异常订单池 | **已有完整实现（部分能力）** | `PC/trade/abnormal/service/AbnormalOrderService.java`、`pay_abnormal_order`、PA/PM/PAA/PAM `*AbnormalOrderController` | 有异常单台账与人工处置；未见基准「24 小时自动终态」调度 |
| 商户出站通知 | **已有完整实现** | `PC/trade/notice/service/NoticeTaskScheduleService.java`（afterCommit + Artemis 延迟重试）、`mch_notice_task`/`mch_notice_record`、`MchNoticeAdminController`/`MchNoticeController` | 含签名 Webhook 输出 |
| 预授权 / 捕获 | **仅配置/模型** | `PayTradeTypeEnum.AUTHORIZE/CAPTURE`、`PC/trade/util/PayTradeAmountUtil.java` 注释、`PayTradeTransition` 允许 authorize 类动作 | 枚举与资金态规则存在；**PU/PA/PM Controller 清单中未见 `/authorize`、`/capture` 端点**，无独立下单编排 |
| 周期代扣 / 合单子单 | **仅配置/模型** | `PayTradeTypeEnum.RECURRING/COMBINE_SUB` 枚举 | 未见 Service/端点/表 |
| 幂等三层 / 查单梯度 / 补单矩阵（六种组合） | **部分实现** | 有 CAS 状态守卫、`PaymentReplayProtectService`、`reqId`、`pay_sync_record`；未见基准定义的三层幂等与六组合矩阵 | 需下一阶段逐条比对 |
| 争议与拒付 | **未见实现** | 无争议单/拒付表与 Service | — |

### 3.7 资金、分账与结算（基准第十章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 资金流水台账 | **已有完整实现** | `PC/trade/flow/service/FundFlowService.java`、`PC/trade/flow/entity/FundFlow.java`、`pay_fund_flow`（注释："只增不改，对账与资金报表底表"） | 含入账金额 `postedAmount` 口径 |
| 退款资金结算（预占/回滚/幂等/CAS） | **已有完整实现** | `PC/trade/runtime/service/refund/RefundSettleService.java` | 这是**退款结算**，不是商户结算 |
| 分账（接收方档案、明细） | **已有完整实现** | `alipay_direct_alloc_receiver`、`wechat_isv_alloc_receiver`、`mock_alloc_receiver`、`pay_alloc_detail`；`PC/trade/alloc/...` | — |
| 可退余额字段 | **仅配置/模型** | `pay_trade.refundable_balance`（SQL 列注释"可退金额"） | 无独立账户/余额账本 |
| 平台余额账户 / 提现 / 保证金 / 内部记账尾差 | **未见实现** | SQL 无 `balance`/`account` 类业务表；无 Service | Grep `balance` 在 SQL 仅命中 `pay_trade.refundable_balance` 与通道商户 `member_code` 注释 |
| 商户结算单 / 结算账户 / 划付回单 | **未见实现** | 无结算单表与 Service | "结算"在源码中均指退款结算或资金动作 |

### 3.8 对账、差异与调账（基准第十一章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 对账底表（资金流水） | **部分实现** | `pay_fund_flow` 注释"对账与资金报表底表" | 仅提供数据基础，无对账动作 |
| 原始响应/回调报文留存（用于对账排障） | **部分实现** | 多个通道 Resp 字段注释如 `CH/sand/.../SandSyncResp.java`「原始响应明文(用于对账/排障)」；`pay_callback_record` | 排障用途，非对账业务 |
| 双层对账 / 差异八类 / 处置五动作 / 24 小时自动终态 / 调账冲正发票 | **未见实现** | 全仓 Grep `对账|reconcile|Settlement` 仅命中注释与排障说明；无对账表、无 ReconcileService/Controller | 结论明确：**dax-pay 无对账业务实现** |

### 3.9 风控与合规（基准第十二章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 支付前风险校验 SPI | **已有完整实现** | `PC/strategy/risk/PayRiskChecker.java`、`PayRiskAssistService.java`、`PR/strategy/DefaultPayRiskChecker.java` | 插件通过 SPI 注入，支付链路广播 |
| IP 黑名单 / 海外 IP 拦截 / 省市地区名单 | **已有完整实现** | `DefaultPayRiskChecker.checkBeforePay()`、`PR/entity/PayBlacklist.java`、`pay_blacklist`、`pay_risk_hit`、`PR/controller/{admin,appadmin}/*` | 省命中后不再查市；未知 IP fail-open |
| 风险命中记录 | **已有完整实现** | `PR/service/PayRiskHitService.java`、`pay_risk_hit` | — |
| 规则引擎 / 风险等级联动 / 巡检报送 / 司法监管 / 数据合规 | **未见实现** | 未在源码中找到 | — |
| 用户标识黑名单 / 门店地理围栏 / 支付后补录 | **未见实现（源码显式声明商业版独占）** | `DefaultPayRiskChecker.java:29,63,68`："用户标识黑名单、门店地理围栏、支付后补录为商业版独占，基础版不做" | 铁证，非推断 |
| 敏感词过滤 | **已有完整实现** | `system_sensitive_word`/`_hit`、`PL-capability-sensitive-word/...`、`PlatformSensitiveWordConfigController` | 属内容合规，非交易风控 |
| TOTP 双因素 / 通行密钥 / 社交登录 | **已有完整实现** | `iam_user_two_factor`、`iam_user_passkey`、`iam_user_social`、`PL-capability-auth/.../UserTwoFactorController` 等 | 账号安全能力 |

### 3.10 开放与集成（基准第十三章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 统一开放 API（签名） | **已有完整实现** | `PU/trade/controller/*`（pay/close/refund/query/sync/alloc/transfer）、`PU/aop/{PaymentVerify,PaymentVerifyAspect,PaymentSignService,PaymentReplayProtectService}.java`、`DaxResult`（含 `sign`/`reqId`/`resTime`） | 类级 `@PaymentVerify` + `@IgnoreAuth`；入参验签、出参签名、Nonce 防重放 |
| 应用与密钥管理 | **已有完整实现** | `mch_app_info`、`mch_credential`、`PC/common/develop/DevelopSignService.java`、`MchDevelopSignController` | — |
| 回调 Webhook（出站） | **已有完整实现** | `mch_notice_task`/`_record`、`NoticeTaskScheduleService`、`NoticeEventEnum`/`NoticeTransportEnum` 等枚举 | 支持延时重试与手动重发 |
| 沙箱 / 生产环境隔离 | **已有完整实现** | `pay_md_product_config.active_env`、`PayEnvEnum`、`_doc/DEPLOYMENT.md`、`DeploymentModeEnforcer` | PROD 启动 fail-fast；通道商户 sandbox 固化 |
| 配额管理 | **未见实现** | 未找到配额表/Service | — |
| 易支付协议插件（V1/V2） | **已有完整实现** | `PY/controller/api/{EasyPayApiV1Controller,EasyPayApiV2Controller}.java`、`PY/service/api/v1|v2/*`、`easy_pay_*` 5 表、`PY/strategy/EasyPayPluginStrategy.java` | 订单/退款/凭证/配置齐全，含回调载荷构建 |

### 3.11 商业化与增长（基准第十四章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 租户生命周期 / 套餐六维 / 账龄催收 / 计量出账 / 账单争议开票 / 续约自动续费 / 营销增值 | **未见实现** | 无相关表、Service、Controller | 全域空白 |
| 平台级移动端应用配置 | **仅配置/模型** | `pay_platform_mobile_app`、`MobileAppController` | 仅为 App 版本配置，非商业化 |

### 3.12 平台治理（基准第十五章）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 审批中心 / 代操作与只看模式 / 任务运维 / 告警值班工单 | **未见实现** | 未在源码中找到 | — |
| 菜单权限与角色授权 | **已有完整实现** | `iam_perm_menu`/`iam_perm_code`/`iam_role_menu`/`iam_role_code`、`PL-capability-auth/.../SaTokenConfigure.java`、`PL-service-iam/.../permission/**` | Sa-Token + RouterCheck 链 |
| 操作/登录/API 审计日志 | **已有完整实现** | `starter_audit_{login,operate,unipay}_log`、`PL-capability-audit-log/.../OperateLogAspectHandler.java`、`PaymentVerifyAspect#publishAudit()` | — |
| 配置中心 | **已有完整实现** | `system_platform_config`、`Platform*ConfigController` 系列（mail/mqtt/oss/sensitive-word/url/website/security/risk） | — |
| 生产部署 fail-fast | **已有完整实现** | `_doc/DEPLOYMENT.md`、`DeploymentModeEnforcer`（SPI 注册于 `common-config/.../META-INF/spring.factories`） | 9 项 ERROR 校验 + 2 项 WARN |

### 3.13 收款设备与播报（基准 6.8 关联）

| 能力 | 判定 | 证据 | 说明 |
|---|---|---|---|
| 虚拟设备 / 码牌管理 | **已有完整实现** | `DV/virtual/service/{MchVirtualDeviceService,VirtualDeviceQrService}.java`、`DV/virtual/controller/MchVirtualDeviceController.java`、`device_virtual`、`device_qr_code`、四端 DeviceQrCodeController | — |
| 商户终端 / 通道终端台账 / 绑定报备 | **已有完整实现** | `PC/device/terminal/{service,strategy,entity}/...`、`device_terminal`、`device_channel_terminal`、`device_terminal_channel_bind` | 含 `ChannelTerminalRegisterParam`/`ChannelTerminalReportParam` |
| 支付成功语音播报 | **已有完整实现** | `DV/audio/consumer/DevicePaySuccessConsumer.java`、`DV/audio/service/AudioBroadcastService.java`、`DV/audio/support/AmountSpeechComposer.java`、`DV/comm/DevicePaySuccessMessage.java` | Artemis 消费 + 金额口语化 |
| 小票打印 | **已有完整实现** | `DV/print/{PrintTerminal,service/PrintPushService,driver/escpos/EscPosCompiler,template/engine/*}.java` | ESC/POS 编译器 + 模板引擎 + 二维码/条码编码 |
| 播报 APP / 收款精灵客户端 | **未见实现（本仓）** | 客户端为独立配套工具（README:167-191）；本仓仅提供 `daxpay-payment-elf` 后端 2 个 Controller | 后端 API 在仓内，桌面/安卓客户端不在 |

---

## 4. dax-pay 架构规范要点（供后续方案设计复用）

### 4.1 分层与命名约定

- 包路径根 `cn.daxpay.open.{platform|payment|channel|device|plugin}.{域}.{层}`；层后缀固定：`entity` / `dao`（`*Mapper` + `*Manager`）/ `convert`（MapStruct）/ `param` / `result` / `service` / `controller` / `strategy` / `enums` / `bo` / `util`。
- 实体与表同名驼峰映射（`PayTrade` → `pay_trade`）；`MchBaseEntity` 子类自动套 `mch_no` 租户过滤。
- 策略抽象统一命名 `Abs{X}Strategy`，通过 `getProduct()` 返回产品编码注册到 `PaymentStrategyFactory`。
- 开放 API 入参统一继承 `MerchantPaymentCommonParam`（含 `mchNo`/`reqId`/`nonceStr`/`timestamp`/`sign`），不继承直接拒绝（`PaymentVerifyAspect:80-93`）。
- Controller 按端加前缀：`Admin*` / `Mch*` / `AppAdmin*` / `AppMerchant*` / `Elf*` / `Uni*`。

### 4.2 统一响应

`PC/common/result/DaxResult.java`：`{code, msg, data, sign, resTime, reqId}`。
- `code` 成功码 `CommonCode.SUCCESS_CODE`；异常也返回同形状（切面统一兜底，避免商户 SDK 适配两套响应）。
- `resTime` 固定东八区 `yyyy-MM-dd HH:mm:ss`；`traceId` 走响应头 `x-trace-id`，不进 body。
- 开放 API 失败同样签名（用平台私钥，不依赖商户上下文）。

### 4.3 异常与错误码

- `PL-core/.../code/{CommonErrorCode,DaxPayErrorCode,PayErrorCode}.java`：DaxPay 段 `20000–20091`（如 `TRADE_STATUS_ERROR=20044`、`VERIFY_SIGN_FAILED=20052`）、系统段 `30000`。
- 异常体系 `BizException` / `BizInfoException`（messageKey + args，走 I18nUtil 本地化）；全局 `RestExceptionHandler`。
- 消息不暴露原始 key 与堆栈；生产 `show-full-message=false`（部署 fail-fast 强校验）。

### 4.4 签名、加密与防重放

- 开放 API：`SHA256withRSA` 双向验签，`@PaymentVerify` 切面统一拦截（`PU/aop/PaymentVerifyAspect.java`）。
- 字段级：AES-256-GCM 透明加密（`SecureAesGcmEncryptor` + `DataEncryptTypeHandler`），密钥轮换支持。
- 传输级：主应用↔通道子应用 AES-GCM 强制开启（`ChannelRestClientSupport.createClient()` 无 key 直接抛异常）。
- 防重放：管理端一次性 nonce + 开放 API `nonceStr` Redis SETNX + 时间窗口（`PaymentReplayProtectService`）。
- 生产密钥全部 `${VAR:?missing}` 环境变量注入（`_doc/DEPLOYMENT.md:75-91`）。

### 4.5 权限隔离与数据隔离（双轴）

- **身份域**：Sa-Token 单一鉴权链 `SaInterceptor → SaRouteHandler → RouterCheck[]`（`SaTokenConfigure.java:22-35`）；`ClientCodeGuardInterceptor` 校验 `x-client-code` 与端点前缀一致，不符返回 401（防跨端凭证串用）。
- **数据域**：`MchNoTenantLineHandler` 实现 MyBatis-Plus `TenantLineHandler`，租户列 `mch_no`；仅对 `MchBaseEntity` 子类生效；运营端 `ADMIN` 全局忽略；非运营端上下文无 mchNo 时 **fail-closed** 抛异常（`MchNoTenantLineHandler.java:25-33,43-56`）。
- 商户上下文来源按端区分：登录 Filter / 验签切面 / 回调 path / 订单引导装载，统一写入 `PaymentContext`（`PC/common/context/`）。

### 4.6 事务与消息

- 通知投递采用 `NoticeTxUtil.afterCommit()`：事务提交后再投 Artemis，投递失败显式记日志 + 手动重发兜底（`NoticeTaskScheduleService.java:22-34`）。
- 退款结算用分布式锁 + CAS 状态更新保证幂等（`RefundService` / `RefundSettleService` / `TradeLockKeys`）。
- 状态变更统一经 `PayTradeTransition.assertLegal()`，并提供 `allowedFrom()` 供 CAS 构造前置态（编程守卫 + CAS 双保险）。

### 4.7 插件 / SPI 机制

| SPI | 接口 | 实现方 | 触发点 |
|---|---|---|---|
| 支付插件 | `PC/strategy/plugin/AbsPayPluginStrategy.java` | `PY/strategy/EasyPayPluginStrategy.java` | `PayPluginAssistService` 广播 paySuccess/payFail/payClose/refundSuccess/refundClose，单策略异常隔离不阻断主流程 |
| 风控检查 | `PC/strategy/risk/PayRiskChecker.java` | `PR/strategy/DefaultPayRiskChecker.java` | `PayRiskAssistService` 支付前校验 |
| 支付策略族 | `AbsProductStrategy`/`AbsNormalPayStrategy`/`AbsRefundStrategy`/`AbsSyncPayOrderStrategy`/`AbsTransferStrategy`/`AbsAllocStrategy`/`AbsPayCloseStrategy` | 各 `daxpay-channel-*` 模块 | `PaymentStrategyFactory` 按 productCode 查找 |
| 启动校验 | `EnvironmentPostProcessor` | `DeploymentModeEnforcer` | `spring.factories` 注册 |
| 设备清理 / 名称解析 | `MerchantDeleteDeviceHookImpl` / `MerchantNameResolverImpl` / `MchDeviceCountSupportImpl` | device/payment 模块 | 由核心层钩子调用 |

### 4.8 国际化与时区

- `common-i18n`、`I18nSupport` 接口、枚举统一 i18n 前缀；中日韩+东盟 10 语种（README:50）。
- 存储统一 UTC（`timestamptz`），开放 API 响应统一东八区格式化（`UnipayTimeFormat`）。

---

## 5. 差异线索（客观记录，留待下一阶段归类，本阶段不做结论）

1. **README 与源码通道数量不一致**：README:64-73 只列 4 个主通道，称聚合通道属商业扩展包；源码实际存在 **37 个** `daxpay-channel-*` 子模块及对应配置表（§1.3、§2.6）。需下一阶段判断是"已开源但文档未更新"还是"骨架代码不可生产"。
2. **README "服务商模式"与基准"服务商主体"语义不同**：dax-pay 指通道 ISV（`wechat_isv_*` 等），基准要求平台服务商公司层/分润/结算账户验真（§3.2）。
3. **"结算"术语错位**：dax-pay 的 `RefundSettleService` 是退款资金结算，基准「商户结算/划付回单」无实现（§3.7）。
4. **风控能力边界被源码注释显式切分**：`DefaultPayRiskChecker.java:29,63,68` 明确商业版独占三项，开源版只做 IP/地区名单（§3.9）。
5. **对账无业务实现**：全仓"对账"均为注释/排障字段（§3.8）。
6. **预授权/周期代扣/合单**：有枚举与资金态规则，无端点与编排（§3.6）。
7. **数据裁剪声明**：`_config/sql/README.md:95,115` 明确开源版无 `agent_*`、`pay_onb_*`、费率/限额/风控配置、费用快照明细。
8. **多端后端齐备、前端不齐**：admin/merchant/app-admin/app-merchant/elf 后端 Controller 均在仓内，小程序前端、收款精灵桌面端、播报 APP 属独立商业/配套包（§1.4、§3.13）。
9. **基准清单已落盘但仍在追加**：`01-requirement-baseline.md` 已生成，当前仅含 BR-001～BR-124（第一～三章），文末保留 `<!-- APPEND-MARKER -->`；本文 §0.4 与 §7 已按已落盘编号校准，并应用「不做项豁免」。第四～二十章清单落盘后需增量比对 BR-125 起条目。
10. **体系归属澄清**：BR-116/118/119 的 RTM 状态（九大管理功能全为「部分」、无商户级停用接口、SaaS 总判定不完全符合）是**文档对 pos-milipay 自身代码库的自述**，不是 dax-pay 的现状；本地图 §3.3「商户注销与清退=部分实现」来自 dax-pay 源码（`ChannelMerchantCleanupStrategy`、`MerchantDeleteDeviceHookImpl`）。两者不可互相引用或混判；下一阶段可作为「文档自身声明的状态」并列展示。

---

## 6. 待澄清与盘点局限

- 本盘点为**静态源码盘点**，未编译、未启动、未连库验证；通道适配器"已有完整实现"仅指源码结构完整（Client/Config/Strategy/Service/Controller/表），**不保证生产可用**。
- 基准清单当前仅落盘 BR-001～BR-124（第一～三章），§3 的全部业务域划分来自基准原文档 21 章标题；BR-125 及后续条目落盘后需增量校准。
- 部分基准条目（如"五步顺序""四分因""幂等三层"）判定为「部分实现」是基于"存在相似机制但未见同口径编排"的保守判断，需下一阶段结合完整基准清单逐条核对。
- 基准 RTM「已实现」要求四项证据齐（文档+代码+权限码审计+验收用例），本盘点只覆盖代码与表结构；凡本文标「已有完整实现」者仍须 QA 阶段用验收用例复核。
- 未找到的实现统一表述为「未在源码中找到」，不以 README 功能列表反推。

---

## 7. 与已落盘基准编号（BR-001～BR-124）的对齐速查

> 仅覆盖产品经理当前已落盘的第一～三章；**不替代**下一阶段逐条四类差异归类。
> 「豁免」= 基准明确不做/边界外/P2/预留，不得判 dax-pay 缺失；「差异候选」= 需下一阶段正式归类。

| BR 编号 | 基准要点 | dax-pay 现状（本文位置） | 提示 |
|---|---|---|---|
| BR-001/002/011/016 | 平台是网关与账本、资金不进平台账户、不做平台钱包 | §2.7、§3.7：无余额账本；有 `pay_fund_flow` 流水 | **豁免**：基准边界，不是缺失 |
| BR-017/032/049 | 不做跨币种、数币 P2、合单预留数据模型 | §3.6：`ECNY_QR`/`COMBINE_SUB` 仅枚举 | **豁免** |
| BR-083/089～092 | 隔离档位 T3 仅登记；白标 P2、域名不参与归属 | §3.11/§3.12：`mch_wx_domain_verify`、`PlatformUrlConfigController` | **豁免**（P2 部分） |
| BR-117 | "删"以停用/清退替代，不得按缺删除接口判缺陷 | 本文未以"缺删除"判缺陷 | **豁免**，下一阶段须遵守 |
| BR-003/018⑦/046 | 未知状态不判成功、逐笔对账与差异处置 | §3.6 异常池部分实现；§3.8 无对账 | **差异候选**（高） |
| BR-004/012/013/014/015/023 | 费率恒等式、版本化快照、价税分润恒等式、有差异不出结算单 | §2.7、§3.7：无费率/分润/结算单表与 Service | **差异候选**（P0 密集） |
| BR-005/007/010/052/059 | 平台服务商主体、三级代理、归属链 L3 | §2.7、§3.2：仅通道 ISV 配置表 | **差异候选**：语义层级不同 |
| BR-018①③④⑦⑧ | P0 九节点闭环：租户开通、商户进件、应用密钥、对账、结算分润 | §3.2/3.3/3.8/3.10：②④⑧缺失，⑦缺失 | **差异候选**（闭环断点） |
| BR-019/020/021/022 | 闭环四件事、失败去向、节点交接不变量 | §3.5/3.6：有 CAS/路由校验；未见显式交接不变量 | 部分实现，需逐条核 |
| BR-026～031 | 渠道资质/报备/进件/划付/验真等阻塞依赖 | §3.1/3.3：通道配置齐，进件与划付通道未见 | 属**外部依赖**，勿与代码缺失混判 |
| BR-034～036 | 监管红线十条、流水 24 个月/日志对账单 5 年留存 | §4.6 有审计日志；**未在源码中找到留存策略配置** | 差异候选，待合规章清单 |
| BR-037/039/093/094 | 四类账号分开建、一号一主体 | §1.4/§3.12：有 admin/merchant + clientCode 守卫，无服务商/直连独立账号域 | **差异候选** |
| BR-040～043 | 被扫收款 3 秒播报、小程序回调为准、幂等键、部分退款三减项 | §3.6/§3.13：设备播报完整、退款单+CAS、`refundable_balance` | 部分实现，三减项规则未见 |
| BR-044/045/047/048 | 服务商代进件、代理分润、欠费 L0–L4、拒付处置 | §3.2/§3.6/§3.11：均未见 | **差异候选** |
| BR-050/051/058 | 十一级入口、四主体多维观察、主链路 | §3 全域：入口有 8/11 类后端支撑 | 部分实现 |
| BR-053～056/060～065 | 号源=渠道×服务商交叉产物、归属唯一、直连哨兵 0、七层模型 | §2.6/§3.1：`mch_channel_merchant` 是通道商户绑定，非「渠道×服务商」号源枢纽 | **差异候选**（模型层） |
| BR-066～076 | 层级硬约束十条（层级≤3、号源唯一、查重、上属关系、归属一致） | §3.1/§3.3：未见对应硬约束校验 Service | 差异候选，待完整清单 |
| BR-077～082 | 五条隔离边界、三档闸门、字段级可见矩阵、成本净利隐藏 | §4.5：`mch_no` 行级 + `ClientCodeGuardInterceptor` + fail-closed；**无四类数据域/字段级列裁剪** | 部分实现（数据面强、字段面弱） |
| BR-084～088 | 权限五层、四类数据域取值、租户自建角色、角色停用 | §4.5：`iam_*` + Sa-Token；无 `SERVICE_PROVIDER`/`DIRECT_MERCHANT` 数据域、租户自建角色未见 | **差异候选** |
| BR-095～103 | 账号生命周期、令牌版本+1 即时失效、离职交接、开通同事务 | §3.12/§4.5：TOTP/密码历史/锁定有；令牌版本与交接未见 | 部分实现 |
| BR-104～109 | 列表/筛选/导出统一契约（size≤200、92 天、脱敏、5 分钟幂等） | 有 ExportConvert 与分页工具；**统一契约未见** | 待 QA 逐项验证 |
| BR-110～114 | SaaS 验收基线（隔离/权限/多渠道/生命周期） | §4.5/§3.1：隔离符合数据面、多渠道 SPI 齐、生命周期缺 | 部分实现 |
| BR-115/116 | RTM 四值口径、九大管理功能全为"部分" | **文档自身声明（pos-milipay 代码库）**；本文四档 ↔ RTM 映射见 §0.4 | 仅方法学对齐；**不是 dax-pay 现状** |
| BR-118 | 文档自述「无商户级停用接口，待实现/16高，不可豁免」 | **文档自身声明（pos-milipay 代码库）**；dax-pay 侧见 §3.3 主体 CRUD 与清理钩子 | 属「文档是否可直接用于开发」的材料；**不得当作 dax-pay 差异结论** |
| BR-119～124 | SaaS 总判定不完全符合、AUD-01～18、验收门禁 | **文档自身声明（pos-milipay 代码库）** | 待基准第四～二十章清单落盘后增量比对；**不是 dax-pay 现状** |

---

## 8. 两体系技术栈对照与冲突维度（供后续方案评估，本阶段不做方案结论）

> 事实来源：team-lead 实测同步 + 本人复核 `D:\Projects\pos-milipay\pom.xml`、`config/local/application-local.yml`、`pay-modules/`、`pay-web/apps/`；dax-pay 侧证据见 §1.1。

### 8.1 技术栈逐维对照

| 维度 | pos-milipay（需求文档所属体系） | dax-pay（对比对象） | 证据 |
|---|---|---|---|
| 后端 JDK | **21** | **25** | `pos-milipay/pom.xml:37-38` / `dax-pay/pom.xml:41` |
| Spring Boot | **3.3.5** | **4.1.2** | `pos-milipay/pom.xml:41` / `dax-pay/pom.xml:9` |
| MyBatis-Plus | 3.5.7（spring-boot3 starter） | 3.5.18.1（+join 1.5.9） | `pos-milipay/pom.xml:42,63` / `dax-pay/pom.xml:51-52` |
| springdoc | 2.5.0 | 3.2.0 | `pos-milipay/pom.xml:43` / `dax-pay/pom.xml:47` |
| 任务调度 | xxl-job 2.4.1 | ShedLock 6.10.0 + Artemis 延时消息 | `pos-milipay/pom.xml:45` / `dax-pay/pom.xml:54` |
| 架构约束测试 | ArchUnit 1.3.0 | 未见对应机制 | `pos-milipay/pom.xml:44` |
| 数据库 | **MySQL 5 库分库**：platform / tenant / summary / archive / sandbox | **PostgreSQL 单库 168 表**（`timestamptz`） | `config/local/application-local.yml:50-54` / `dax-pay/_config/sql/table.sql` |
| 多租户 | `pay-isolation` 模块 + 分库（tenant 独立库、summary/archive 只读） | `mch_no` 行级 + `clientCode` 守卫，单库 | `pos-milipay/pom.xml:19` / `dax-pay/PC/common/tenant/MchNoTenantLineHandler.java` |
| 认证 | `security.token-secret`（本地配置态） | **Sa-Token 1.46.0** + TOTP/Passkey/社交登录 | `application-local.yml:46-47` / `dax-pay/pom.xml:56` |
| 加密 | `pay-crypto` 模块 + KEK 环境变量注入 | AES-GCM（`SecureAesGcmEncryptor`）+ BouncyCastle + RSA 验签 | `pos-milipay/pom.xml:16`、`application-local.yml:41-45` / §4.4 |
| 消息中间件 | 未见 Artemis；通知归 `pay-notify` | **Apache Artemis 2.57.0** | `pos-milipay/pom.xml:29` / `dax-pay/pom.xml:63-64` |
| 前端 | Vue 3 + Pinia 3 + **antdv-next** + Vite，pnpm/turbo monorepo，四端 **op/sp/mch/dm** | dax-pay-ui（Vben 体系）运营/商户两端 + 独立 H5 网关 | team-lead 实测 / `dax-pay/README.md:25-27` |
| 通道对接 | `pay-adapters` 模块（主应用内嵌） | **37 个通道子应用适配器**，SDK 隔离独立部署 | `pos-milipay/pom.xml:20` / `dax-pay/README.md:55-62` |
| 部署形态 | modular monolith + MySQL 分库 + xxl-job | 主应用 + 通道子应用 + PG + Redis + Artemis | §1.1/§1.3 |
| 许可证 | pos-milipay 自身 | **LGPL-3.0-or-later**，商业扩展包另计 | `dax-pay/README.md:12,257` |

### 8.2 冲突点清单（下一阶段逐条评估）

1. **运行时版本鸿沟**：JDK 21→25、Spring Boot 3.3.5→4.1.x 跨两个大版本；Spring Boot 4 基于 Spring Framework 7 / Jakarta EE 11，MyBatis-Plus starter 与 springdoc 需同步跨代升级；dax-pay 的 `DeploymentModeEnforcer` 启动校验体系与 pos-milipay 配置体系不通用。
2. **数据库方言与分库模型**：MySQL 5 库分库 ↔ PostgreSQL 单库；SQL 方言、时间类型（datetime ↔ `timestamptz`）、雪花主键、Flyway 迁移脚本需重写；`platform/tenant/summary/archive/sandbox` 分库路由在 dax-pay 单库模型中无直接对应，需重建读写分离与归档策略。
3. **权限与租户模型**：pos 要求四类数据域 `PLATFORM/SERVICE_PROVIDER/MERCHANT/DIRECT_MERCHANT`（BR-085）且令牌唯一来源（BR-086）；dax-pay 仅 `clientCode` + `mch_no` 两轴，无服务商/直连数据域与字段级列裁剪（§4.5、§7）。任何"复用 dax-pay 权限体系"的方案都需扩展所有查询谓词与令牌载荷。
4. **调度机制**：xxl-job 分布式任务 ↔ ShedLock + Artemis 延时消息；对账、结算、超时关单等定时任务需更换实现载体与运维入口。
5. **部署与运维**：单体 ↔ 主应用+通道子应用多进程；通道传输密钥 `CHANNEL_ONE/TWO_TRANSPORT_KEY`、RSA/AES 环境变量模板、生产 fail-fast 校验项均需重新设计。
6. **前端四端不对齐**：pos 的 `sp`（服务商）与 `dm`（直连商户）两端在 dax-pay 无对应端（dax 仅 admin/merchant + H5）；组件体系 antdv-next ↔ Vben 也不同，前端几乎无法直接复用。
7. **复用边界初判（供决策，非结论）**：dax-pay 的支付内核、状态机守卫、策略工厂、通道适配器、验签加密可作为**设计参考或局部移植**；平台层（租户/权限/分库/调度）与前端需重建。"以 dax-pay 为基础"实质上等价于更换整套技术栈与数据库，迁移成本高，须由 team-lead 决策。
8. **合规**：dax-pay 核心 LGPL-3.0-or-later，聚合通道/小程序前端/模拟联调等属商业扩展包，若移植需单独评估授权边界。

---

## 附：核心证据文件速查

| 证据 | 路径 |
|---|---|
| 支付状态机 | `daxpay-payment/daxpay-payment-core/src/main/java/cn/daxpay/open/payment/trade/runtime/statemachine/PayTradeTransition.java` |
| 路由内核 | `daxpay-payment/daxpay-payment-core/src/main/java/cn/daxpay/open/payment/route/service/runtime/PayRouteService.java` |
| 策略工厂 | `daxpay-payment/daxpay-payment-core/src/main/java/cn/daxpay/open/payment/strategy/PaymentStrategyFactory.java` |
| 支付编排 | `daxpay-payment/daxpay-payment-core/src/main/java/cn/daxpay/open/payment/trade/runtime/service/pay/normal/NormalPayService.java` |
| 退款结算 | `daxpay-payment/daxpay-payment-core/src/main/java/cn/daxpay/open/payment/trade/runtime/service/refund/RefundSettleService.java` |
| 插件广播 | `daxpay-payment/daxpay-payment-core/src/main/java/cn/daxpay/open/payment/trade/runtime/service/plugin/PayPluginAssistService.java` |
| 开放验签切面 | `daxpay-payment/daxpay-payment-unipay/src/main/java/cn/daxpay/open/payment/unipay/aop/PaymentVerifyAspect.java` |
| 开放交易 API | `daxpay-payment/daxpay-payment-unipay/src/main/java/cn/daxpay/open/payment/unipay/trade/controller/UniTradeController.java` |
| 数据隔离 | `daxpay-payment/daxpay-payment-core/src/main/java/cn/daxpay/open/payment/common/tenant/MchNoTenantLineHandler.java` |
| 身份域守卫 | `daxpay-platform/daxpay-platform-capability/capability-auth/src/main/java/cn/daxpay/open/platform/capability/auth/interceptor/ClientCodeGuardInterceptor.java` |
| Sa-Token 配置 | `daxpay-platform/daxpay-platform-capability/capability-auth/src/main/java/cn/daxpay/open/platform/capability/auth/configuration/SaTokenConfigure.java` |
| 通道传输加密 | `daxpay-platform/daxpay-platform-common/common-spring/src/main/java/cn/daxpay/open/platform/common/spring/channel/ChannelRestClientSupport.java` |
| 风控边界声明 | `daxpay-plugin/daxpay-plugin-risk/src/main/java/cn/daxpay/open/plugin/risk/strategy/DefaultPayRiskChecker.java:25-71` |
| 部署 fail-fast | `_doc/DEPLOYMENT.md` |
| 数据模型真相源 | `_config/sql/table.sql`（168 表）、`_config/sql/README.md` |
