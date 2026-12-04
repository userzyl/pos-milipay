# 15 渠道接入与适配器 SPI

> 层级：技术层
> 定位：技术实现层规范化基线，自包含；业务口径以本套文档编号互指，不依赖外部文档。
> 验收：本文验收要点全项通过

> 边界：路由决策逻辑见 16；证书与密钥存储见 20；签名算法通用规则见 12 §3。

---

## 1. 设计目标与边界

| 目标 | 做法 |
|---|---|
| 渠道差异只允许出现在适配器层 | 主干代码（校验/路由/状态机/记账）零渠道分支 |
| 新增渠道不改主干 | 实现 SPI + 配号源参数 + 注册能力位 |
| 六态归一无歧义 | 判定顺序固定，兜底为"未知"（13 §4） |
| 可测试 | 每个适配器带契约测试桩（录制/回放） |

**反模式**：`if (channel == "WX")` 出现在交易模块里。此类分支一旦出现，路由与对账都会被污染。

---

## 2. SPI 接口

```java
public interface ChannelAdapter {
    String channelCode();                       // wxpay / alipay / unionpay / dcep
    Capability capabilities();                  // 能力位

    PayResponse pay(PayRequest req);            // 下单
    QueryResponse query(QueryRequest req);      // 查单（关单前强制）
    CloseResponse close(CloseRequest req);      // 关单
    RefundResponse refund(RefundRequest req);   // 退款
    RefundResponse queryRefund(RefundQueryRequest req);
    SplitResponse split(SplitRequest req);      // 分账
    SplitResponse reverseSplit(SplitReverseRequest req); // 分账回退

    CallbackParseResult parseCallback(CallbackRequest req); // 回调解析 + 验签
    ReconFileResult fetchReconFile(ReconFileRequest req);   // 对账单拉取
    ChannelError mapError(Throwable t);         // 异常归一
}
```

### 2.1 DTO 契约（禁止 `Map<String,Object>` 跨层）

**`PayRequest`**：`tenantId`(String,必填)、`payNo`(String,必填,全局唯一)、`amount`(long,必填,分)、`currency`(String,必填,ISO4217)、`scene`(String,必填,枚举)、`subject`(String,必填,≤128)、`body`(String,选填,≤512)、`appId`(String,必填)、`sourceId`(String,必填)、`notifyUrl`(String,必填,平台主域)、`expireAt`(Instant,必填)、`clientIp`(String,选填)、`extra`(JsonNode,选填,仅渠道扩展)。

**`PayResponse`**：`channelOrderNo`(String,必填)、`payParams`(JsonNode,必填,前端调起参数)、`raw`(String,选填,原文)、`code`(六态,必填)。

**`QueryRequest`**：`tenantId`、`payNo`、`channelOrderNo`(二选一必填)、`amount`(long,选填,校验用)。**`QueryResponse`**：`code`、`channelStatus`(String,必填)、`paidAt`(Instant,选填)、`raw`。

**`CloseRequest`**：`tenantId`、`payNo`、`channelOrderNo`。**`CloseResponse`**：`code`、`closed`(boolean)、`raw`。

**`RefundRequest`**：`tenantId`、`refundNo`(必填,全局唯一)、`payNo`、`channelOrderNo`、`refundAmount`(long,必填,分)、`totalAmount`(long,必填,分)、`reason`(String,必填,≤128)。**`RefundResponse`**：`code`、`channelRefundNo`(String,选填)、`refundedAt`(Instant,选填)、`raw`。**`RefundQueryRequest`**：`tenantId`、`refundNo`、`channelRefundNo`(二选一必填)。

**`SplitRequest`**：`tenantId`、`splitNo`、`payNo`、`channelOrderNo`、`receivers`(List<Receiver>,必填,≥1)、`totalAmount`、`currency`。`Receiver`：`receiverNo`(必填)、`amount`(long,必填)、`ratioBp`(int,选填,与 amount 二选一)、`desc`(String,选填)。**`SplitResponse`**：`code`、`channelSplitNo`、`raw`。**`SplitReverseRequest`**：`tenantId`、`splitNo`、`channelSplitNo`、`amount`(long,必填)、`reason`。

**`CallbackRequest`**：`channelCode`、`headers`(Map<String,String>,仅 header)、`body`(String,必填)、`sourceId`(String,必填)、`receivedAt`(Instant)。**`CallbackParseResult`**：`code`、`eventType`(String,枚举)、`payNo`/`refundNo`(按事件类型必填)、`channelOrderNo`、`amount`(long,选填)、`status`(String,必填)、`raw`、`verified`(boolean,必填)。

**`ReconFileRequest`**：`channelCode`、`settleDate`(LocalDate,必填)、`roundNo`(int,必填)、`sourceId`(String,必填)。**`ReconFileResult`**：`fileName`、`fileHash`(SHA-256,必填)、`content`(InputStream,必填)、`rowCount`(int)、`amountTotal`(long)。

**`ChannelError`**：`channelCode`、`channelCodeRaw`(String,必填)、`platformCode`(String,必填,必须在 13 中存在)、`retryable`(boolean,必填)、`message`(String,必填,对外脱敏)、`raw`(String,选填,仅日志)。每个适配器必须提供“渠道码 → 13 错误码”的映射表；映射不到的渠道码一律归 `SYSTEM_ERROR`，不得透传渠道原文。

| 约定 | 说明 |
|---|---|
| 返回值统一为 `{code: 六态, data, raw}` | 六态由适配器判定，主干只消费六态 |
| DTO 类型 | 每个方法使用具名 DTO；禁止 `Map<String,Object>`、`JSONObject`、`Object[]` 跨层传递业务字段 |
| 异常不得外抛业务语义 | 抛 `AdapterException` 仅表示"适配器自身故障"，由主干按系统错处理 |
| `raw` 原样保留 | 落库供争议举证；对外不可见 |
| 无状态 | 适配器不持有租户/号源上下文，全部经 `Request` 传入 |

---

## 3. 能力位（Capability）

| 能力位 | 说明 | 缺失时行为 |
|---|---|---|
| `SUPPORT_REFUND` | 支持退款 | 退款路由跳过该渠道 |
| `SUPPORT_PARTIAL_REFUND` | 支持部分退款 | 部分退款给明确拒绝码 |
| `SUPPORT_REVERSE` | 支持撤销 | 走退款路径 |
| `SUPPORT_CLOSE` | 支持关单 | 关单仅本地收口（须查单确认） |
| `SUPPORT_SPLIT` | 支持分账 | 分账降级为线下（07-6） |
| `SUPPORT_SPLIT_REVERSE` | 支持分账回退 | 回退转人工 |
| `SUPPORT_RECON_FILE` | 提供对账文件 | 对账改人工导入 |
| `SUPPORT_NOTIFY` | 支持异步回调 | 全靠查单收敛（成本高，需评估） |
| `AMOUNT_UNIT` | 金额单位（分/元） | 必填，缺失拒绝注册 |
| `MAX_AMOUNT` / `MIN_AMOUNT` | 单笔上下限 | 用于限额三层取严 |

**能力位是路由的输入之一**（16 §3），不是文档说明。

---

## 4. 号源接入四要素 → 参数装配

上线的硬条件是四要素齐全（07-1 §2）：

| 要素 | 落库位置 | 装配方式 |
|---|---|---|
| 服务商商户号（`mch_id`） | `source_param` | 注入 `PrepayRequest` |
| 密钥/证书 | `source_param`（密文） | 解密后注入；**不在日志中出现** |
| 回调地址 | `source_param` | 平台统一回调入口 + 号源路由参数 |
| 超时/重试参数 | `source_param` | 读超时、连接超时、最大重试次数 |

**缺一不许上线**，校验在号源状态变更时执行；运行期检测到参数缺失，直接返回 `10500001`（适配器未注册/参数不全），不允许发起渠道请求。

---

## 5. 六态归一（判定顺序固定）

```text
1) 验签通过？
   否 → 接口层错误（配置/证书问题），保持处理中，告警
2) 命中成功码 且 金额三校验通过（订单金额/实付金额/优惠金额）？
   是 → 成功
   否 → 金额不符按渠道规则处置（差额进入对账差异，不直接改单）
3) 命中明确失败码？
   是 → 失败
4) 命中处理中码？
   是 → 处理中
5) 超时 / 网络中断 / 5xx / 响应不可解析？
   是 → 未知（保持处理中 + 查单）
6) 兜底 → 未知
```

**三条硬约束**：

1. **金额三校验不通过不得判成功**。判成功会造成账实不符且商户已发货。
2. **无法归类一律未知**，绝不判失败。判失败会导致商户重新下单、用户被扣两次。
3. **接口层错误与系统级错误不计入渠道成功率统计**，否则渠道健康看板会被配置问题污染。

---

## 6. 渠道差异对照（实现要点）

| 维度 | 微信 | 支付宝 | 银联/银行 | 数币 |
|---|---|---|---|---|
| 签名 | 平台证书 / 私钥签名 | RSA2 | 证书 + 报文签名 | 运营机构密钥 |
| 报文 | JSON | JSON / 表单 | 表单 / XML（按银行） | JSON |
| 异步回调 | 支持 | 支持 | 部分支持 | 部分支持 |
| 关单 | 支持 | 支持 | 按机构 | 有限 |
| 撤销 | 部分 | 不支持（走退款） | 支持 | 有限 |
| 分账 | 支持 | 支持 | 少量 | 不支持 |
| 对账文件 | 支持 | 支持 | 按机构 | 部分 |

**不允许平台层"统一"掉渠道差异**：差异在适配器内消化，对外只暴露平台统一语义。

### 6.1 能力矩阵（`Capability` 的取值来源）

每个适配器必须声明支持的能力，主干按此裁剪，禁止运行时靠 try-catch 探测。

| 能力码 | 含义 | 不支持时的平台行为 |
|---|---|---|
| `PAY` | 下单 | 不可路由到该号源（候选集排除） |
| `QUERY` | 查单 | 不下发查单任务；未知态只能靠回调收敛 |
| `CLOSE` | 关单 | 超时单不主动关，仅标记 |
| `REVERSE` | 撤销 | 只走退款 |
| `REFUND` | 退款 | 该号源不支持退款，退款需换渠道或人工 |
| `REFUND_QUERY` | 退款查询 | 退款态靠回调，无回调则人工核 |
| `SPLIT` | 分账 | 分账能力位不可对租户开放 |
| `SPLIT_REVERSE` | 分账回退 | 同上 |
| `CALLBACK` | 异步回调 | 只能查单收敛，实时性下降 |
| `RECON_FILE` | 对账文件 | 只能做平台侧单边对账（无渠道侧比对） |

**规则**：`capabilities()` 必须返回**静态声明**（编译期常量），不得运行时探测；声明与实现不一致视为缺陷（验收时逐项调用验证）。

### 6.2 新增渠道实现规格（8 步中「实现适配器」的展开）

15 §11 给了 8 步流程，此处补第 4 步「实现适配器」的具体产出物——**每个渠道必须交这六份，缺一不算完成**：

| # | 产出物 | 内容要求 | 验收方式 |
|---:|---|---|---|
| 1 | 能力声明 | `capabilities()` 按 §6.1 逐项填 | 与实现对照，声明的必须真能跑 |
| 2 | 字段映射表 | 平台 DTO 字段 ↔ 渠道字段，逐字段列，含转换规则 | 表里每个字段在代码中有对应赋值 |
| 3 | 签名/验签规格 | 待签串构造顺序、编码、密钥用途、验签失败返回码 | 用官方示例报文双向验证 |
| 4 | 六态映射表 | 渠道状态值 → 平台六态（§5） | 穷举渠道文档里的所有状态值 |
| 5 | 错误码映射表 | 渠道错误码 → 13 号平台码，映射不到归 `SYSTEM_ERROR` | 穷举 + 未知码必须落兜底 |
| 6 | 对账文件解析规则 | 文件格式、分隔符、编码、金额单位、表头校验、异常行处理 | 用真实对账文件跑通 |

**字段映射表的固定格式**（第 2 项产出物模板）：

| 平台字段 | 渠道字段 | 类型转换 | 必填 | 缺失处理 | 备注 |
|---|---|---|---|---|---|
| `payNo` | `out_trade_no` | 直传 | 是 | — | 全局唯一 |
| `amount` | `total_fee` | 分 → 分（不换算） | 是 | — | **禁止元/分混用** |
| `subject` | `body` | 截断至 128 | 是 | — | 超长按平台截断，不报错 |
| `expireAt` | `time_expire` | ISO8601 → 渠道格式 | 是 | — | 时区固定 UTC+8 |
| … | … | … | … | … | 逐字段补全 |

**三条纪律**：

1. **金额只用分**：平台内部一律 `long` 分，适配器负责与渠道单位换算，换算点必须唯一且在映射表登记。元/分混用是资金事故的头号原因。
2. **缺字段显式报错**：渠道返回缺必需字段时抛 `AdapterException`，不得用默认值补。
3. **原文留证**：`raw` 必须原样保留完整报文体，供争议举证；不得只存解析后的结构。

---

## 7. 金额与字段映射

| 项 | 规则 |
|---|---|
| 单位 | 平台内一律分；适配器负责与渠道单位互转（元↔分），转换必须有单测覆盖边界（0.01 / 9999999.99） |
| 币种 | 默认 CNY；非 CNY 走独立配置 |
| 渠道状态码 | 适配器映射为六态 + 保留原码；原码落库供排障 |
| 商品描述 | 截断到渠道上限，超长截断并记录 |
| 商户单号 | 用平台 `pay_no` 作为渠道 `out_trade_no`（保证全平台唯一，避免跨号源重号） |

**为什么用平台单号而非商户单号**：同一商户单号可能在多个号源/渠道重试，用商户单号会在渠道侧撞单。

---

## 8. 超时与重试

| 动作 | 读超时 | 连接超时 | 重试 | 重试后失败处理 |
|---|---|---|---|---|
| 下单 | 按渠道（默认 5s） | 2s | 最多 2 次（**仅连接失败可重试**） | 未知 → 查单 |
| 查单 | 3s | 2s | 3 次退避 | 进异常池 |
| 退款 | 5s | 2s | 2 次（连接类） | 未知 → 退款查单 |
| 关单 | 3s | 2s | 2 次 | 保持处理中，人工 |
| 分账 | 5s | 2s | **不自动重试** | 查单确认后人工 |

**"业务超时不重试"**：下单读超时后渠道可能已成功，重试会造成二次下单。只有"连接未建立"这类确定未送达的错误才允许重试。

---

## 9. 回调入口与验签

| 项 | 要求 |
|---|---|
| 入口 | 平台统一 URL，路径带 `channelCode` + `sourceId`（不可被猜测的标识） |
| 验签 | 适配器 `parseNotify` 内完成；失败即拒绝并记安全日志 |
| 幂等 | 按渠道流水号 + 平台单号去重；重复回调返回成功（避免渠道无限重发） |
| 处理 | 收到即落库并返回成功，业务收敛异步做（回调超时会导致渠道重发） |
| 顺序 | 回调早于下单返回（极少数竞态）：先落"预收"记录，后续匹配 |

---

## 10. 对账文件拉取

| 项 | 要求 |
|---|---|
| 粒度 | 按渠道 × 账期（T-1） |
| 触发 | 定时任务（25 §3） |
| 校验 | 文件摘要（MD5/签名）验证；行数校验；金额合计校验 |
| 解析 | 适配器提供字段映射，主干只做标准化入库 |
| 失败 | 重试阶梯 + 告警；多次失败转人工上传 |

---

## 11. 新增渠道接入清单（8 步）

1. 实现 `ChannelAdapter` + 能力位声明。
2. 提供字段映射表（渠道字段 ↔ 平台字段），标注不可映射项。
3. 提供六态映射表（含成功码、失败码、处理中码清单）。
4. 编写签名/验签实现，接入 20 的密钥模块（不得自行读配置文件）。
5. 编写契约测试桩（录制真实报文，回放断言六态）。
6. 注册到适配器注册表（启动时校验能力位完整性，缺失即启动失败）。
7. 配置号源参数（四要素），走号源上线校验。
8. 灰度：单号源小流量 → 对比成功率与耗时 → 放量。

---

## 12. 验收要点

1. 主干代码无渠道字符串分支（扫描 `if (channel`）。
2. 适配器注册表缺失能力位时启动失败（fail-closed）。
3. 六态判定：伪造"成功码但金额不符"响应，必须判未知或进差异，不得判成功。
4. 超时重试：连接失败重试、读超时不重试（有单测）。
5. 金额换算边界（0.01 / 大额）单测通过。
6. 回调验签失败拒绝并记安全日志；重复回调返回成功且不重复收敛。
7. 能力位缺失时路由自动跳过该渠道（不是运行时报错）。
8. 对账文件摘要不符时拒绝入库并告警。
9. 渠道原码落库可查；对外响应不含渠道原文（12 §2.3）。
10. 新增渠道按 8 步可完成，未修改主干文件（git 变更范围可验证）。
