import type { QueryParams } from '@pos-web/request'
import { http } from './instance'

/**
 * 风控规则（运行时 snake_case）。
 *
 * ⚠️ 字段必须与 `/v1/admin/risk/rules` 的**实际返回**一致（见 fixtures/seed.ts 的
 * `FixtureRiskRule`）。曾经这里写的是另一套字段名（`rule_version` / `rule_type` /
 * `dimension` / `priority` / `effective_from` / `condition_json`），接口一个都没返回：
 * 详情弹窗里 6 个字段空着，`String(value.priority)` 直接渲染出 `undefined`。
 *
 * 教训：**类型定义不是"我们希望的字段"，而是"接口实际给的字段"**。
 * 对不上时改页面/类型，不改接口（接口是冻结面）。
 */
export interface RiskRule {
  readonly rule_no: string
  readonly rule_name: string
  readonly status: string
  readonly risk_level: string
  readonly scene: string
  readonly threshold: string
  readonly action: string
  readonly version_no: number
  readonly hit_count: number
}

export interface RiskRuleDraft {
  readonly rule_no?: string
  readonly rule_name: string
  readonly threshold: string
  readonly risk_level?: string
  readonly scene?: string
  readonly action?: string
}

export function fetchRiskRules(): Promise<RiskRule[]> {
  return http.get<RiskRule[]>('/v1/admin/risk/rules')
}

export function fetchRiskRuleDetail(ruleNo: string): Promise<RiskRule> {
  return http.get<RiskRule>('/v1/admin/risk/rules/detail', { rule_no: ruleNo })
}

export function publishRiskRule(draft: RiskRuleDraft, idempotencyKey: string): Promise<RiskRule> {
  return http.post<RiskRule>('/v1/admin/risk/rule', draft, { idempotencyKey })
}

/* ------------------------------------------------------------------ *
 * 名单库 / 巡检 / 保全 / 取证 / 处置 / AML / 司法 / 评级
 * 08 §3 ⑧ 与 12 §12：一码一接口，读接口均按租户或单号过滤。
 * ------------------------------------------------------------------ */

/** 名单库条目（RiskListPO）。object_mask 已脱敏，object_hash 只用于比对。 */
export interface RiskListEntry {
  readonly list_no: string
  readonly list_type: string
  readonly object_type: string
  readonly object_mask: string | null
  readonly scope: string | null
  readonly tenant_id: string | null
  readonly source: string | null
  readonly effective_from: string | null
  readonly expire_at: string | null
  readonly status: string
}

export function fetchRiskLists(query: QueryParams): Promise<RiskListEntry[]> {
  return http.get<RiskListEntry[]>('/v1/admin/risk/lists', query)
}

export interface RiskListDraft {
  readonly list_type: string
  readonly object_type: string
  readonly object_value: string
  readonly object_mask?: string
  readonly scope?: string
  readonly tenant_id?: string
  readonly source?: string
  readonly effective_from?: string
  readonly expire_at?: string
}

export function addRiskList(draft: RiskListDraft, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/risk/list', draft, { idempotencyKey })
}

/** 移除名单必须给原因，审计要能回答"谁在什么时候认为不该拦"。 */
export function removeRiskList(
  listNo: string,
  reason: string,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>(
    '/v1/admin/risk/list/remove',
    { list_no: listNo, reason },
    { idempotencyKey }
  )
}

/** 巡检任务（RiskInspectionPO）。 */
export interface RiskInspection {
  readonly inspect_no: string
  readonly tenant_id: string | null
  readonly mch_no: string | null
  readonly inspect_type: string | null
  readonly trigger_ref: string | null
  readonly result: string | null
  readonly findings: string | null
  readonly inspector: string | null
  readonly inspected_at: string | null
  readonly next_at: string | null
}

export function fetchRiskInspections(query: QueryParams): Promise<RiskInspection[]> {
  return http.get<RiskInspection[]>('/v1/admin/risk/inspections', query)
}

export interface RiskInspectionDraft {
  readonly tenant_id: string
  readonly mch_no: string
  readonly inspect_type: string
  readonly trigger_ref?: string
  readonly result: string
  readonly findings?: string
  readonly inspector: string
  readonly inspected_at?: string
}

export function createRiskInspection(
  draft: RiskInspectionDraft,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/risk/inspection', draft, { idempotencyKey })
}

/** 司法保全（LegalHoldPO）。冻结范围用 scope_type + scope_ref 两级表达。 */
export interface LegalHold {
  readonly hold_no: string
  readonly tenant_id: string | null
  readonly scope_type: string | null
  readonly scope_ref: string | null
  readonly block_targets: string | null
  readonly reason: string | null
  readonly authority: string | null
  readonly doc_ref: string | null
  readonly registered_at: string | null
  readonly released_at: string | null
  readonly approver: string | null
  readonly status: string
}

export function fetchRiskHolds(query: QueryParams): Promise<LegalHold[]> {
  return http.get<LegalHold[]>('/v1/admin/risk/holds', query)
}

/**
 * 司法保全登记（§12.5）。
 *
 * 字段必须与后端 `LegalHoldService.RegisterCommand` 对齐：
 * `tenant_id / scope_type / scope_ref / reason / authority / doc_ref`。
 * 原来前端发 `{hold_no, requester, doc_ref, scope}`，与后端完全对不上——
 * **法院来函无法登记，等于合规事故**，而且错误信息是"缺少保全范围"，
 * 很难联想到是字段名不同。
 *
 * `scope_type` 与 `scope_ref` 是成对的：只说"冻结什么类型"而不说是哪一条，
 * 保全范围无法落地；反之亦然。
 */
export type LegalHoldScopeType = 'TENANT' | 'MERCHANT' | 'SOURCE' | 'ACCOUNT'

export interface LegalHoldDraft {
  readonly tenant_id: string
  readonly scope_type: LegalHoldScopeType
  readonly scope_ref: string
  /** 保全理由：法院文书案由或监管要求原文，审计要能追溯。 */
  readonly reason: string
  /** 发起机关：法院全称或监管机构名称。 */
  readonly authority: string
  readonly doc_ref: string
}

/** 保全范围类型的中文标签（用于表单选择与详情展示）。 */
export const LEGAL_HOLD_SCOPE_LABEL: Readonly<Record<LegalHoldScopeType, string>> = {
  TENANT: '整个租户',
  MERCHANT: '指定商户',
  SOURCE: '指定号源',
  ACCOUNT: '指定账户'
}

export function registerRiskHold(draft: LegalHoldDraft, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/risk/hold', draft, { idempotencyKey })
}

export function releaseRiskHold(
  holdNo: string,
  approver: string,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>(
    '/v1/admin/risk/hold/release',
    { hold_no: holdNo, approver },
    { idempotencyKey }
  )
}

/** 取证包（EvidencePackagePO）：file_hash 是唯一可复核的完整性凭据。 */
export interface EvidencePackage {
  readonly package_no: string
  readonly hold_no: string | null
  readonly tenant_id: string | null
  readonly scope: string | null
  readonly row_cnt: number | null
  readonly file_ref: string | null
  readonly file_hash: string | null
  readonly generated_by: string | null
  readonly approved_by: string | null
  readonly purpose: string | null
  readonly generated_at: string | null
}

export function fetchRiskEvidences(query: QueryParams): Promise<EvidencePackage[]> {
  return http.get<EvidencePackage[]>('/v1/admin/risk/evidences', query)
}

export interface EvidenceDraft {
  readonly tenant_id: string
  readonly hold_no: string
  readonly scope: string
  readonly row_cnt: number
  readonly file_ref: string
  readonly file_hash: string
  readonly generated_by: string
  readonly approved_by: string
  readonly purpose: string
}

export function generateRiskEvidence(draft: EvidenceDraft, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/risk/evidence', draft, { idempotencyKey })
}

/** 处置记录（DispositionRecordPO）：deadline 到期后必须落到终态。 */
export interface RiskDisposition {
  readonly disposition_no: string
  readonly tenant_id: string | null
  readonly mch_no: string | null
  readonly operator: string | null
  readonly reason: string | null
  readonly deadline: string | null
  readonly scope: string | null
  readonly scope_value: string | null
}

export function fetchRiskDispositions(query: QueryParams): Promise<RiskDisposition[]> {
  return http.get<RiskDisposition[]>('/v1/admin/risk/dispositions', query)
}

export interface DispositionDraft {
  readonly tenant_id: string
  readonly mch_no: string
  readonly operator: string
  readonly reason: string
  readonly deadline: string
  readonly scope: string
  readonly scope_value: string
}

export function createRiskDisposition(
  draft: DispositionDraft,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/risk/disposition', draft, { idempotencyKey })
}

/** 反洗钱报送（AmlReportPO）：金额单位分，tx_refs 是逗号分隔的交易号。 */
export interface AmlReport {
  readonly report_no: string
  readonly tenant_id: string | null
  readonly mch_no: string | null
  readonly report_type: string | null
  readonly amount_fen: number | null
  readonly tx_refs: string | null
  readonly receiver: string | null
  readonly submitted_at: string | null
  readonly status: string
}

export function fetchAmlReports(query: QueryParams): Promise<AmlReport[]> {
  return http.get<AmlReport[]>('/v1/admin/risk/aml', query)
}

export interface AmlDraft {
  readonly report_no: string
  readonly tenant_id: string
  readonly mch_no: string
  readonly report_type: string
  readonly amount_fen: number
  readonly tx_refs: string
  readonly receiver: string
  readonly submitted_at?: string
}

export function submitAmlReport(draft: AmlDraft, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/risk/aml/report', draft, { idempotencyKey })
}

/** 司法协查（JudicialAssistPO）：执行必须双人在场，executor1/2 都要落。 */
export interface JudicialAssist {
  readonly assist_no: string
  readonly hold_no: string | null
  readonly requester: string | null
  readonly doc_ref: string | null
  readonly scope: string | null
  readonly executed_at: string | null
  readonly executor1: string | null
  readonly executor2: string | null
  readonly result: string | null
  readonly record_ref: string | null
}

export function fetchJudicialAssists(holdNo?: string): Promise<JudicialAssist[]> {
  return http.get<JudicialAssist[]>('/v1/admin/risk/judicial', { hold_no: holdNo || undefined })
}

export function executeJudicialAssist(
  payload: {
    readonly assist_no: string
    readonly executor1: string
    readonly executor2: string
    readonly result: string
    readonly record_ref: string
  },
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/risk/judicial/execute', payload, { idempotencyKey })
}

/** 风险评级（RiskLevelPO）。 */
export interface RiskLevelRecord {
  readonly level_no: string
  readonly tenant_id: string | null
  readonly mch_no: string | null
  readonly level: string | null
  readonly changed_from: string | null
  readonly score: number | null
  readonly basis: string | null
  readonly operator: string | null
  readonly changed_at: string | null
}

export function fetchRiskLevelHistory(tenantId: string, mchNo: string): Promise<RiskLevelRecord[]> {
  return http.get<RiskLevelRecord[]>(
    `/v1/admin/risk/levels/${encodeURIComponent(tenantId)}/${encodeURIComponent(mchNo)}/history`
  )
}

export interface RiskLevelChangeDraft {
  readonly tenant_id: string
  readonly mch_no: string
  readonly target_level: string
  readonly score?: number
  readonly basis: string
  readonly operator: string
  readonly manual?: boolean
}

export function changeRiskLevel(
  draft: RiskLevelChangeDraft,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/risk/level/change', draft, { idempotencyKey })
}
