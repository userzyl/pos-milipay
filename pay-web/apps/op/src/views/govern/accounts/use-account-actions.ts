import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import {
  createAccount,
  disableAccount,
  handoverAccount,
  resetAccountPassword,
  updateAccount,
  type AccountRow,
  type RoleRow
} from '@/api/approval-execute'

/**
 * 账号写操作的全部编排（需求 §3.11、§15.1，F-14）。
 *
 * 抽成 composable 而不是写在 `.vue` 里的理由：这五个动作**共用同一套
 * 错误处理、加载态、一次性密码与回读逻辑**，写在页面里会和列表渲染缠在一起，
 * 之后想给第二个入口（例如服务商端自管子账号）复用就要复制一遍——
 * 而复制出来的版本往往只改了其中几个动作的错误处理，行为随即不一致。
 *
 * 一条纪律贯穿所有动作：**写成功后必须回读**。不回读时列表停留在旧快照，
 * 用户会以为操作没生效并再点一次；停用/交接这类动作重复执行的代价是真实的。
 */
export interface OneTimePasswordState {
  readonly scene: 'reset' | 'initial'
  readonly label: string
  readonly password: string
  readonly note?: string
}

export function useAccountActions(onChanged: () => Promise<void>) {
  const busy = ref(false)
  const actionError = ref('')
  const notice = ref('')
  const oneTime = ref<OneTimePasswordState | null>(null)
  const filters = reactive({ status: '', keyword: '' })

  function resetMessages(): void {
    actionError.value = ''
    notice.value = ''
  }

  function asRow(value: unknown): AccountRow {
    return value as AccountRow
  }

  async function create(payload: {
    login_name: string
    real_name: string
    mobile: string
    subject_no: string
    role_code: string
    data_scope: string
  }): Promise<boolean> {
    busy.value = true
    resetMessages()
    try {
      const result = await createAccount(payload, createIdempotencyKey())
      /*
       * 后端生产环境不回明文密码（由短信通道下发），离线 fixtures 才回。
       * 有明文时显示一次性卡片；没有时给出"已下发"提示——两种分支都不能
       * 让操作者以为"没返回密码 = 建号失败"。
       */
      if (result.initial_password) {
        oneTime.value = {
          scene: 'initial',
          label: `${payload.real_name}（${payload.login_name}）· ${result.account_no}`,
          password: result.initial_password,
          note: result.note
        }
      } else {
        notice.value = `账号 ${payload.login_name}（${result.account_no}）已创建。${result.note}`
      }
      await onChanged()
      return true
    } catch (caught) {
      actionError.value = describeRequestError(caught)
      return false
    } finally {
      busy.value = false
    }
  }

  async function update(
    value: unknown,
    payload: { account_no: string; real_name: string; role_code: string }
  ): Promise<void> {
    const row = asRow(value)
    busy.value = true
    resetMessages()
    try {
      const result = await updateAccount(payload, createIdempotencyKey())
      notice.value = `账号 ${row.login_name} 已更新：${result.note}`
      await onChanged()
    } catch (caught) {
      actionError.value = describeRequestError(caught)
    } finally {
      busy.value = false
    }
  }

  async function disable(value: unknown, reason: string): Promise<void> {
    const row = asRow(value)
    busy.value = true
    resetMessages()
    try {
      const result = await disableAccount(
        { account_no: row.account_no, reason },
        createIdempotencyKey()
      )
      // 结果里的 `note` 会点名"名下资源需通过交接转出"，原样给出比改写更准确。
      notice.value = `账号 ${row.login_name} 已停用。${result.note}`
      await onChanged()
    } catch (caught) {
      actionError.value = describeRequestError(caught)
    } finally {
      busy.value = false
    }
  }

  async function resetPassword(value: unknown): Promise<void> {
    const row = asRow(value)
    busy.value = true
    resetMessages()
    try {
      const result = await resetAccountPassword(row.account_no, createIdempotencyKey())
      // 明文只在离线 fixtures 里出现；生产后端只回下发状态，不能假装"没显示密码"。
      if (result.new_password) {
        oneTime.value = {
          scene: 'reset',
          label: `${row.real_name}（${row.login_name}）· ${row.account_no}`,
          password: result.new_password,
          note: result.note
        }
      } else {
        notice.value = `账号 ${row.login_name} 的密码重置已下发。${result.note}`
      }
    } catch (caught) {
      actionError.value = describeRequestError(caught)
    } finally {
      busy.value = false
    }
  }

  async function handover(
    value: unknown,
    payload: { to_account_no: string; reason: string }
  ): Promise<void> {
    const row = asRow(value)
    busy.value = true
    resetMessages()
    try {
      const result = await handoverAccount(
        { from_account_no: row.account_no, ...payload },
        createIdempotencyKey()
      )
      notice.value = `已从 ${row.login_name} 交接给 ${payload.to_account_no}。${result.note}`
      await onChanged()
    } catch (caught) {
      actionError.value = describeRequestError(caught)
    } finally {
      busy.value = false
    }
  }

  const hasFilter = computed(() => filters.status !== '' || filters.keyword.trim() !== '')

  function clearFilters(): void {
    filters.status = ''
    filters.keyword = ''
  }

  return {
    busy,
    actionError,
    notice,
    oneTime,
    filters,
    hasFilter,
    clearFilters,
    create,
    update,
    disable,
    resetPassword,
    handover
  }
}

/**
 * 关键字与状态都在本地过滤：治理场景账号是**小表**（几十到几百行），
 * 来回请求反而慢，且每次请求都会让表格闪一下。
 *
 * 若将来账号量上千，这里应改为服务端筛选——判定线是"首屏响应时间"，
 * 不是"技术上能不能本地过滤"。
 */
export function filterAccounts(
  rows: readonly AccountRow[],
  filters: { readonly status: string; readonly keyword: string }
): readonly AccountRow[] {
  const keyword = filters.keyword.trim().toLowerCase()
  return rows.filter((row) => {
    if (filters.status && row.status !== filters.status) return false
    if (!keyword) return true
    return (
      row.login_name.toLowerCase().includes(keyword) ||
      row.real_name.toLowerCase().includes(keyword) ||
      row.account_no.toLowerCase().includes(keyword)
    )
  })
}

/**
 * 空态说明：必须区分「筛掉了」与「真的没有」。
 *
 * 两种成因对应的下一步动作完全不同——前者是"清空筛选"，后者是"去新建"。
 * 合成一句"暂无数据"时，用户只会去翻筛选项，然后怀疑系统丢了数据。
 */
export function accountEmptyText(filteredCount: number, totalCount: number): string {
  if (filteredCount === 0 && totalCount > 0) {
    return '当前筛选条件（关键字或状态）把所有账号都排除了。账号本身是有的，清空筛选即可重看。'
  }
  return '还没有任何账号。账号由管理员在「新建账号」里创建；若刚建完却看不到，请确认是否被状态筛选挡住。'
}

/** 供页面用的角色名解析（角色列表已经拉到页面里，这里只做查表）。 */
export function roleNameOf(roles: readonly RoleRow[], code: string): string {
  return roles.find((row) => row.role_code === code)?.role_name ?? code
}
