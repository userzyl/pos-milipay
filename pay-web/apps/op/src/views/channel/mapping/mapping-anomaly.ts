import type { MappingRow } from '@/api/mapping'

/**
 * 映射台账的两条硬规则判定（需求 §4.13.5、AUD-03、AUD-10）。
 *
 * 纯函数、不发请求，页面只负责渲染结论。
 *
 * **一商户一号**：同一平台商户号对应多个不同 `sub_mch_id` 即异常——
 * 同一个商户在不同渠道重复报备，交易身份会随批次漂移，事后无法按商户对平。
 * （"同一子商户号被多个商户共用"由 `@/api/mapping` 的 `checkMappings` 负责，
 * 这里不重复实现，避免两处判定漂移。）
 *
 * **不得用平台号代替子商户号**：只认各渠道**平台号**的特征号段，不按
 * "以 10 开头"猜。理由：微信子商户号本身就是 `10` 开头的 10 位数字，
 * 拿"10 开头"当异常会把整张台账标红，假告警比不告警更糟
 * （`@/api/mapping` 的注释给出同样结论）。最终拒绝在下单前置校验（服务端），
 * 此处只是提前告警。
 */

/** 平台商户号特征号段：微信 18/19 开头 10 位；支付宝 2088 开头 16 位；银联 898 开头 15 位。 */
export const PLATFORM_NO_PATTERNS: readonly {
  readonly channel: string
  readonly pattern: RegExp
}[] = [
  { channel: '微信支付', pattern: /^1[89]\d{8}$/ },
  { channel: '支付宝', pattern: /^2088\d{12}$/ },
  { channel: '银联·银行', pattern: /^898\d{12}$/ }
]

/** 命中平台号特征即返回命中的渠道名，否则 null。 */
export function platformNoHit(subMchId: string): string | null {
  const value = subMchId.trim()
  if (!value) return null
  return PLATFORM_NO_PATTERNS.find((item) => item.pattern.test(value))?.channel ?? null
}

export interface PlatformNoSuspect {
  readonly mappingNo: string
  readonly mchName: string
  readonly subMchId: string
  readonly matchedChannel: string
}

/** 疑似用平台号代替子商户号的映射（逐条）。 */
export function platformNoSuspects(rows: readonly MappingRow[]): readonly PlatformNoSuspect[] {
  return rows.flatMap((row) => {
    const hit = platformNoHit(row.sub_mch_id)
    return hit
      ? [
          {
            mappingNo: row.mapping_no,
            mchName: row.mch_name,
            subMchId: row.sub_mch_id,
            matchedChannel: hit
          }
        ]
      : []
  })
}

/**
 * 一商户多号：`mch_no → 去重后的 sub_mch_id 列表`，只保留长度 > 1 的。
 *
 * 预先算成 Map 而不是在模板里对每行做嵌套过滤：台账可能上百行，
 * 模板里每行扫全表会把渲染变成 O(n²)。
 */
export function multiSubIdMerchants(
  rows: readonly MappingRow[]
): ReadonlyMap<string, readonly string[]> {
  const all = new Map<string, string[]>()
  for (const row of rows) {
    const list = all.get(row.mch_no) ?? []
    if (!list.includes(row.sub_mch_id)) list.push(row.sub_mch_id)
    all.set(row.mch_no, list)
  }
  const bad = new Map<string, readonly string[]>()
  for (const [mchNo, subs] of all) if (subs.length > 1) bad.set(mchNo, subs)
  return bad
}

/** 同一 (渠道, 子商户号) 被多少个不同平台商户占用。 */
export function subMchOwnerCounts(rows: readonly MappingRow[]): ReadonlyMap<string, number> {
  const owners = new Map<string, Set<string>>()
  for (const row of rows) {
    const key = `${row.channel_name}|${row.sub_mch_id}`
    const set = owners.get(key) ?? new Set<string>()
    set.add(row.mch_no)
    owners.set(key, set)
  }
  const counts = new Map<string, number>()
  for (const [key, set] of owners) counts.set(key, set.size)
  return counts
}

export interface RowFlag {
  readonly label: string
  readonly severe: boolean
}

/** 逐行异常标签；无异常返回空数组（表格里显示"—"）。 */
export function rowFlags(
  row: MappingRow,
  multi: ReadonlyMap<string, readonly string[]>,
  ownerCounts: ReadonlyMap<string, number>
): readonly RowFlag[] {
  const flags: RowFlag[] = []
  const subs = multi.get(row.mch_no)
  if (subs) flags.push({ label: `一商户多号（${subs.length} 个）`, severe: true })
  if ((ownerCounts.get(`${row.channel_name}|${row.sub_mch_id}`) ?? 0) > 1) {
    flags.push({ label: '子商户号跨商户共用', severe: true })
  }
  const hit = platformNoHit(row.sub_mch_id)
  if (hit) flags.push({ label: `疑似用${hit}平台号代替`, severe: true })
  if (!row.receipt_no) flags.push({ label: '缺渠道回执', severe: false })
  return flags
}
