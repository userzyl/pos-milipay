import type { RateVersionStatus } from '@/api/rate'

/**
 * 费率版本六态的展示映射（需求 §5.7.2）。
 *
 * 为什么不复用 `PayStatusTag` + `resolveStatus`：`shared/status.ts` 的 `approval`
 * 字典只有五态（待提交/审批中/已通过/已驳回/已执行），没有 `PENDING_EFFECT` /
 * `EFFECTIVE` / `EXPIRED` / `DRAFT`。查不到时 `resolveStatus` 会**原样回显码值**，
 * 界面上就会出现 `PENDING_EFFECT` 这种英文串——这在账务系统里是不可接受的。
 *
 * 因此这里给本域单独一套标签，复用 `PayStatusTag` 的**视觉**（软底胶囊），
 * 但文案由本地字典决定。等 `shared` 补齐费率域字典后，删掉这个文件即可。
 */
export interface RateStatusView {
  readonly label: string
  readonly tone: 'success' | 'processing' | 'warning' | 'error' | 'default'
}

export const RATE_STATUS_VIEW: Readonly<Record<RateVersionStatus, RateStatusView>> = {
  DRAFT: { label: '草稿', tone: 'default' },
  APPROVING: { label: '审批中', tone: 'processing' },
  PENDING_EFFECT: { label: '待生效', tone: 'warning' },
  EFFECTIVE: { label: '生效中', tone: 'success' },
  EXPIRED: { label: '已失效', tone: 'default' },
  REJECTED: { label: '已驳回', tone: 'error' }
}

export function rateStatusView(status: string): RateStatusView {
  return RATE_STATUS_VIEW[status as RateVersionStatus] ?? { label: status, tone: 'default' }
}
