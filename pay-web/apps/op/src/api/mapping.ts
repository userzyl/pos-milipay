import type { PageResult } from '@pos-web/request'
import { http } from './instance'

/**
 * 渠道进件与子商户号映射台账（需求 §4.13.5，P-OP-20）。
 *
 * 这一页存在的唯一理由：**一商户一号是合规底线**。
 * 每笔交易上送的商户身份必须是该商户在渠道侧报备的真实子商户号，
 * 不得用平台号或服务商号代替（§1.6 红线 9、§4.11.7 红线 10）。
 *
 * 页面除了展示台账，还要把「替代会被拒」显式写成验收口径——
 * 否则运营看着 `sub_mch_id` 这一列会以为"随便填个号能跑通沙箱就行"。
 */

export interface MappingRow {
  readonly mapping_no: string
  readonly mch_no: string
  readonly mch_name: string
  readonly sp_name: string
  readonly channel_name: string
  readonly source_no: string
  readonly sub_mch_id: string
  readonly apply_no: string
  readonly bound_at: string
  /** 渠道侧回执号；未开通时为 null。回执是唯一开通依据（§4.13.6）。 */
  readonly receipt_no: string | null
}

export interface MappingQuery {
  readonly keyword?: string
  readonly channel_name?: string
  readonly page?: number
  readonly page_size?: number
}

export function fetchMappings(query: MappingQuery): Promise<PageResult<MappingRow>> {
  return http.getPage<MappingRow>('/v1/admin/channel/mappings', { ...query })
}

/** 台账自检项：逐条给判定结果，不合成一个"正常/异常"总开关。 */
export interface MappingCheck {
  readonly key: string
  readonly label: string
  readonly passed: boolean
  readonly detail: string
}

/**
 * 台账自检（纯函数，不发请求）。
 *
 * 只判"从数据本身就能读出"的两件事，不猜：
 * ① 同一渠道下 `sub_mch_id` 是否被多个平台商户共用（违反一商户一号）；
 * ② 有子商户号却没有渠道回执（平台"已提交"≠渠道"已开通"）。
 *
 * **刻意不做"子商户号是否形似平台号"的字面校验**：通道给的子商户号与平台号
 * 在位数上可能天然相近，靠字符串猜会造出假告警，比不告警更糟。
 * 这条规则的执行点是下单前置（服务端），页面只负责把规则写清楚。
 */
export function checkMappings(rows: readonly MappingRow[]): readonly MappingCheck[] {
  const seen = new Map<string, string>()
  const duplicated: string[] = []
  for (const row of rows) {
    const key = `${row.channel_name}|${row.sub_mch_id}`
    const owner = seen.get(key)
    if (owner && owner !== row.mch_no) duplicated.push(`${row.channel_name} / ${row.sub_mch_id}`)
    else seen.set(key, row.mch_no)
  }
  const noReceipt = rows.filter((row) => !row.receipt_no)
  return [
    {
      key: 'unique',
      label: '一商户一号：同渠道子商户号唯一',
      passed: duplicated.length === 0,
      detail:
        duplicated.length === 0
          ? '同一渠道下每个子商户号只归属一个平台商户'
          : `以下子商户号被多个平台商户共用：${duplicated.join('、')}。渠道侧会以最后一次报备为准，前一个商户的交易会串号`
    },
    {
      key: 'receipt',
      label: '有子商户号即有渠道回执',
      passed: noReceipt.length === 0,
      detail:
        noReceipt.length === 0
          ? '全部映射都能回溯到渠道回执号'
          : `${noReceipt.length} 条映射尚无回执号（${noReceipt
              .map((row) => row.mch_name)
              .join('、')}）：平台"已提交"不等于渠道"已开通"，这些映射不得用于下单`
    }
  ]
}

/** 台账四条硬规则，直接对应需求原文，页面以此作为"为什么必须一商户一号"的解释。 */
export const MAPPING_RULES: readonly { readonly title: string; readonly body: string }[] = [
  {
    title: '一商户一号',
    body: '同一 (渠道, 渠道子商户号) 只能归属一个平台商户；同一渠道不可跨服务商重复报备，重复进件被拒并给出四项提示。'
  },
  {
    title: '不得用平台号或服务商号代替',
    body: '下单前置校验「商户 ↔ 号源 ↔ 应用标识 ↔ 渠道子商户号」四方一致；用平台号代替子商户号会被直接拒绝并告警（红线 10）。'
  },
  {
    title: '不允许原地改子商户号',
    body: '映射变更只能走迁移 / 换绑或转签；历史交易按写入时的映射快照统计，不受后续变更影响。'
  },
  {
    title: '失效不等于删除',
    body: '失效后新交易禁止，历史交易仍按原映射统计；报备保留不低于 90 天且不短于渠道退款 / 拒付窗口。'
  }
]
