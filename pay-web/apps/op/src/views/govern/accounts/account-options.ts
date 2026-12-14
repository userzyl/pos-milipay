/**
 * 账号与角色的**选项与文案**（需求 §3.11、§15.1，F-14）。
 *
 * 为什么单独成文件：数据域顺序与"能否选"的规则是**安全边界**，不是展示偏好。
 * 放在 `.vue` 里时，两处面板会各写一份，改一处忘另一处就等于开了一个越权口子。
 */
import type { PayTableColumn } from '@pos-web/ui'

/** 数据域，按"权限从大到小"排列（`scopeWithin` 用的就是这个顺序）。 */
export const DATA_SCOPE_OPTIONS = [
  { value: 'PLATFORM', label: '平台' },
  { value: 'SERVICE_PROVIDER', label: '服务商' },
  { value: 'MERCHANT', label: '商户' },
  { value: 'DIRECT_MERCHANT', label: '直连商户' }
] as const

export const SCOPE_LABEL: Readonly<Record<string, string>> = {
  PLATFORM: '平台',
  SERVICE_PROVIDER: '服务商',
  MERCHANT: '商户',
  DIRECT_MERCHANT: '直连商户'
}

export const ACCOUNT_STATUS_OPTIONS = [
  { value: '', label: '全部' },
  { value: 'ACTIVE', label: '正常' },
  { value: 'DISABLED', label: '停用' }
] as const

/**
 * 可选角色权限点（演示口径）。
 *
 * 真实环境应由后端下发可授予清单；这里固化的原因是：
 * 权限点勾选**不能自由输入**——自由输入等于让人手拼权限码，
 * 拼错时角色会静默少一项能力，而界面上看不出任何异常。
 */
export const PERMISSION_GROUPS = [
  {
    key: 'merchant',
    label: '商户与进件',
    codes: [
      'merchant.profile.read',
      'merchant.profile.review',
      'merchant.apply.review',
      'merchant.kyc.read'
    ]
  },
  {
    key: 'trade',
    label: '交易与退款',
    codes: ['trade.order.page', 'trade.order.detail', 'trade.order.close', 'trade.refund.read']
  },
  {
    key: 'finance',
    label: '资金与结算',
    codes: [
      'finance.settlement.read',
      'finance.payout.read',
      'finance.recon.read',
      'finance.deposit.read'
    ]
  },
  {
    key: 'sp',
    label: '服务商',
    codes: ['sp.profile.read', 'sp.profile.review', 'sp.profit.read', 'sp.rate.read']
  },
  {
    key: 'govern',
    label: '治理',
    codes: ['gov.account.read', 'gov.role.read', 'gov.approval.read', 'gov.log.read']
  }
] as const

/**
 * 一次性密码的展示文案（重置密码与初始密码共用）。
 *
 * 这段话必须完整出现，不能简写成"请妥善保管"：
 * 后端不提供查询，用户一旦关了弹窗就再也拿不到，只能再重置一次。
 */
export const ONE_TIME_PASSWORD_NOTICE =
  '只显示这一次。关闭后无法再次查看——系统不保存可查的明文密码，只能重新重置。' +
  '请勿通过聊天工具明文发送，建议当面或走安全渠道转交，并要求本人首次登录立即改密。'

/**
 * 账号列表列定义。
 *
 * 放在这里而不是 `.vue` 里：列宽会随文案长度反复调整，而调整时不该顺带碰逻辑。
 * `actions` 列固定 220：四个行内动作（编辑/停用/重置/交接）在更窄的列里会折成两行，
 * 折行后按钮与旁边的说明文字会错位。
 */
export const ACCOUNT_COLUMNS: readonly PayTableColumn[] = [
  { key: 'account_no', title: '账号号', dataIndex: 'account_no', width: 100 },
  { key: 'login_name', title: '登录名', dataIndex: 'login_name', width: 140 },
  { key: 'real_name', title: '姓名', dataIndex: 'real_name', width: 110 },
  { key: 'mobile_mask', title: '手机号', dataIndex: 'mobile_mask', width: 120 },
  { key: 'subject_name', title: '所属主体', dataIndex: 'subject_name', width: 140 },
  { key: 'data_scope', title: '数据域', dataIndex: 'data_scope', width: 100 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 80 },
  { key: 'created_at', title: '创建时间', dataIndex: 'created_at', width: 120 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 220 }
]
