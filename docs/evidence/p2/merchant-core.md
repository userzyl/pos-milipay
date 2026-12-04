# P2-03 商户/进件核心切片证据

> 环境：Compose MySQL（`mili_pay_platform` + `mili_pay_tenant`）；应用 local。样例数据验收后清理。

## 1. 数据层

- 24 张商户域表 PO/Mapper（T-67～T-83、T-93/94、T-122～T-125、T-128）从已评审 DDL 生成。
- 商户表在 **tenant** 库，通过独立 `tenantSqlSessionFactory/tenantSqlSessionTemplate` 路由；
  identity/channel 仍走 platform，避免多 `@MapperScan` 互相覆盖（本次实测曾把 tenant_lease 路由到 tenant 库，已修复）。

## 2. 契约与依赖

- `MerchantQueryApi`：按 `(tenant_id, mch_no)` 返回商户快照（状态/入口/类目/风险等级）。
- 进件绑定号源只经 `ChannelQueryApi.availableSources` 校验，未直接查 channel 表（Q-22 方向落实）。

## 3. 验收

| 接口 | 结果 |
|---|---|
| `GET /v1/admin/mch/list?status=ACTIVE` | 200，返回样例 M0001 |
| `GET /v1/admin/mch/detail` | 200，tenant+商户维度 |
| `POST /v1/mch/apply` | 200，生成进件单 SUBMITTED/PENDING |
| `POST /v1/admin/mch/apply/advance` | SUBMITTED→REVIEWING 成功 |
| `GET /v1/mch/apply/list` | 200，返回进件单 |

- `ApplymentStateMachine`：七步 + 补件回环 + 终态不可逆，2 个测试。
- 全量 **113 个，0 失败**。

## 4. 剩余表与入口判定（补充）

- 22 张表通用管理：`GET/POST /v1/admin/merchant/entity/{type}?tenant_id=...`、`/v1/mch/entity/{type}`；`app_secret` 只回显 tail。
- 入口三步判定：渠道直连标记（`ChannelQueryApi.directExclusive`）+ 既有服务商绑定 + 合同类型；冲突返回 `10200015`，成功写 `entry_mode_evid`。
- 验收：store 新增/列表；DIRECT 进件成功且 evid 含 `channelMode/contractType/boundSpNo`；渠道直连+INDIRECT 合同被拒绝 10200015。
- KYC/KYB 表设计草案：`docs/db/KYC-KYB补充表设计草案.md`（待评审，不落库）。

## 5. 未完成

- 进件入口间连/直连的“三步判定”当前按 sourceNo 是否为空近似，证据快照 `entry_mode_evid` 未写；见 Q-26。
- 其余 22 张表的服务/管理接口、KYC/KYB、密钥/费率/门店/终端完整流程待后续。
- 真实渠道进件依赖渠道沙箱/官方接口，当前未接入；mock/sandbox 仅测试层。
