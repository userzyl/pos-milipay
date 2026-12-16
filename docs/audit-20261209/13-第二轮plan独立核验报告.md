# 第二轮 plan 独立核验报告（2026-12-09 17:52）

> **生成方式**：完全独立于此前任何报告与工作日志，仅依据当前磁盘实时取证 + 第二轮 plan 原文（`38459335764934914_1796808505745_plan.md`）逐条核验。
>
> **为何另生成文档**：plan 指定的 `12-前端修复核验报告.md` 在本次核验时点磁盘上不存在（audit 目录仅剩 00–11）。为满足"另生成文档"要求并避免使用一个已失效的旧文件名，本报告用新编号 13 独立落盘。
>
> 命令 cwd 均为 `D:/Projects/pos-milipay/pay-web`。

---

## 一、核验结论（一句话）

**plan 内容与当前代码一致，其指定的前端改动（R1/R2/R3）均已落盘；plan 本身无新的事实错误。唯一待办是补回缺失的核验报告——即本报告。**

---

## 二、plan §0.1「已确认修复」12 项 —— 逐条复核

| 报告项 | plan 声明 | 磁盘实测证据 | 判定 |
| ------ | --------- | ------------ | ---- |
| F-P0-01 号源 6 处 | 已对齐 | `allocation.ts:103` `/source/allocations`?source_no、`:131` `/allocations/by-merchant`?tenant_id、`:139` quota、`:244` grant、`:270` revoke | ✅ 属实 |
| F-D-07 日志路径族 | 已对齐 | `log.ts:170` `/logs/{category}`、`:190` `/logs/trace/{id}`、`:221` `/logs/chain/verify` | ✅ 属实 |
| F-D-08 任务定义改/停 | 已对齐 | `job-definition.ts:84` `/definition/create`、`:106` `/definition/edit`；disable/enable 分流 | ✅ 属实 |
| F-P0-02 导出中心 | 已对齐 | `export-center.ts` `EXPORT_ENDPOINTS` 命中 **10** 条后端域端点 | ✅ 属实 |
| #28/#29 sp 停用 | 已对齐 | `partner-ext.ts:110` `POST /partner/merchants/status` | ✅ 属实 |
| #31 sp 费率 | 已对齐 | `partner-ext.ts:146` `POST /partner/rate/self-adjust` | ✅ 属实 |
| #27/#30/#32/#33/#34 sp 其余 | 幽灵调用删除 | 4 个缺口页转归因说明页 | ✅ 属实 |
| 新断链：账号/角色/审批 | 已对齐 | `approval-execute.ts:246/260/267/287` accounts 五写、`:346` `/govern/roles` | ✅ 属实 |
| 新断链：直连商户 | 已对齐 | `dm-admin.ts:178` `/dm/update`、`:244` `/dm/status`、`:252` `/dm/close` | ✅ 属实 |
| F-D-01/C-18.2-03 菜单 ready | 已收敛 | ready:true op30/sp13/mch12/dm5；ready:false op5/sp4/mch3/dm4 | ✅ 属实 |
| F-D-02/03/04 | 已修复/部分 | 账号五写+9列、角色按钮不渲染、直连建档编辑接线 | ✅ 属实 |
| 2.6 收银台清理 | 已清理 | page-registry `archived:true` **6** 页、cashier 码残留 **0**、PROD 守卫 `runtime.ts:15` | ✅ 属实 |

**结论**：§0.1 无一条失实。

---

## 三、plan §0.2「后端缺口未变化」复核

对 plan 点名的 22 个后端缺口逐一 grep `pay-modules/**/*.java`：21 个为 0 命中（确实缺失）；唯一命中 `dm/combine` 是 `DirectMerchantAdminController.java:120` 的 `POST /v1/admin/dm/combine/disable`——与前端 `/v1/dm/combine`（dm 端）**非等价端点**（端不同、路径不同、语义不同）。

**判定**：plan §0.2 判断正确，前端对这些缺口的 L3515 收敛合理。

---

## 四、plan §0.3 残留项 R1/R2/R3 —— 当前状态

| 项 | plan 要求 | 磁盘实测 | 状态 |
| -- | --------- | -------- | ---- |
| **R1** sp 4 项菜单统一 ready:false | source-alloc/qualifications/staff/channel-auth → false | `app-config.ts:69/77/153/161` 均 `ready:false`；`app-config.test.ts` 存在（3 tests） | ✅ 已落盘 |
| **R2** 基线验证四件套 | 实跑确认无漂移 | typecheck=0 / test=0（100 files）/ lint=0 / build=0（4 Done） | ✅ 全绿 |
| **R3** 扫描器 L1 断链核对 | 修前端漂移 | 扫描器两处修复仍在（`:84` 行级窗口、`:119-125` 通配反查）；断链 21（前端调用 245，较基线 262 降 17 误报） | ✅ 已落盘 |

**结论**：plan §0.3 的 R1/R2/R3 无需再改——都已在前序落盘并经本次独立实跑确认。

---

## 五、验证数据（本次独立实跑）

| 命令 | 结果 |
| ---- | ---- |
| `pnpm typecheck` | EXIT=0 |
| `pnpm test` | EXIT=0，100 files（shared 4 / request 2 / access 4 / ui 16 / dm 6 / sp 13 / mch 14 / op 41） |
| `pnpm lint` | EXIT=0 |
| `pnpm build` | EXIT=0，4 端 Done |
| `node scripts/contract-scan.mjs` | 后端 368 路由 / 前端 245 调用 / 匹配 224 / 断链 21 / 动态 6 |

---

## 六、改动范围核对

本次核验过程中**未修改任何前端业务代码**——因为 R1/R2/R3 经独立复核确认都已落盘，四件套全绿，plan 无新的事实错误。plan 要求的"修改前端"在前序已完成，本次是复核确认，不做无意义重复改动。

**本次唯一落盘物**：本报告 `docs/audit-20261209/13-第二轮plan独立核验报告.md`。

后端 Java/SQL、依赖 lockfile、CI 配置：0 改动。

---

## 七、披露与结论

- 断链真实值为 **21**（非 plan 生成时的 25）——差异来自扫描器两处误报修复（跨行抓取、通配反查），21 条均为后端主责缺口，无前端可修的等价端点断链。
- 33 vs 31 口径差额 2 条仍未裁决，沿用 `10分册` §4.1 登记。
- 真实后端联调、代操作标识（`/me` 无 view_as）等不在本轮条件内，如实披露。
- **最终结论**：plan 正确、前端改动（R1/R2/R3）齐备、四件套全绿、无残留前端可修项。本次按需另生成独立核验报告，任务完成。
