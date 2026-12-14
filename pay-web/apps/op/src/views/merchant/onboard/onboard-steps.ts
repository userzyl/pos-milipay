/**
 * A 商务开通的流程定义与文案（需求 §5.1 A 路径）。
 *
 * 单独成文件而不是写在 `.vue` 里：`<script setup>` 不允许 `export`，
 * 且七步顺序既要给步骤条用，也要给页面的"当前推进到第几步"计算用。
 */

export interface OnboardStep {
  readonly key: string
  readonly label: string
  readonly hint: string
}

/**
 * §5.1 A 路径七步（原文顺序，不得重排）。
 *
 * `hint` 写的是"这一步做完意味着什么"——商务容易把「建号」当成交付完成，
 * 而实际上建号之后还有分配号源、签合同、录保证金三件才能置启用。
 */
export const ONBOARD_STEPS: readonly OnboardStep[] = [
  { key: 'submit', label: '提交企业资质', hint: '执照 / 法人证件 / 对公账户' },
  { key: 'review', label: '审核主体', hint: '真实性 + 经营范围' },
  { key: 'create', label: '建号', hint: '数据域 = 本服务商及下级' },
  { key: 'assign', label: '分配渠道与号源', hint: '至少一个渠道，否则无事可做' },
  { key: 'prereq', label: '签约与保证金', hint: '合同 + 费率确认书 + 保证金规则' },
  { key: 'activate', label: '置启用', hint: '前五步齐备才可执行' }
]

/** 步骤 key → 序号（1 起），用于"当前推进到第几步"。 */
export function stepNo(key: string): number {
  const index = ONBOARD_STEPS.findIndex((step) => step.key === key)
  return index < 0 ? 0 : index + 1
}
