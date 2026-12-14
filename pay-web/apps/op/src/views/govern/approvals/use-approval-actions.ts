import { computed, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { canExecute, fetchApprovalRecords, type ApprovalRecord } from '@/api/approval-execute'
import { decideApproval } from '@/api/govern'

/**
 * 审批两段编排（需求 §3.11、§15.3，F-12）。
 *
 * 后端实测只有 decide 与 escalate，**没有** `/approvals/execute`：
 * 本 composable 因此只负责「拉取 + 审批」，不再发起执行请求。
 * 「已通过·待执行」的状态语义完整保留，提示明确说明执行由下游系统完成——
 * 这比放一个必然 404 的按钮诚实，也避免操作者误以为单据已经生效。
 */
export function useApprovalActions(onChanged: () => Promise<void>) {
  const rows = ref<readonly ApprovalRecord[]>([])
  const loading = ref(true)
  const listError = ref('')
  const actionError = ref('')
  const notice = ref('')
  const status = ref('')

  /**
   * 待执行单据数。只用于提示，不用于渲染执行按钮：
   * 看到"有 N 张待执行"的人应该去下游系统处理，而不是在这个页面找按钮。
   */
  const pendingExecute = computed(() => rows.value.filter((row) => canExecute(row)).length)

  async function load(): Promise<void> {
    loading.value = true
    listError.value = ''
    try {
      // 浅拷贝：fixtures 返回模块级同一数组，直接赋值不触发重渲染。
      rows.value = [...(await fetchApprovalRecords(status.value || undefined))]
    } catch (caught) {
      listError.value = describeRequestError(caught)
    } finally {
      loading.value = false
    }
  }

  async function decide(row: ApprovalRecord, decision: 'APPROVE' | 'REJECT'): Promise<void> {
    const hint =
      decision === 'REJECT'
        ? `驳回 ${row.approval_no}，请填写意见（至少 2 个字）`
        : `确认通过审批单 ${row.approval_no}？\n请填写审批意见（至少 2 个字）。\n注意：通过后目标对象不会变更，仍需下游系统执行才生效。`
    const input = window.prompt(hint)
    if (!input?.trim()) return
    actionError.value = ''
    notice.value = ''
    try {
      await decideApproval(
        { approval_no: row.approval_no, decision, comment: input.trim() },
        createIdempotencyKey()
      )
      /*
       * 通过后必须明确告诉操作者"事情还没生效"。
       * 只刷新列表时，状态从「待审批」变成「已通过·待执行」——两个词都含"已"，
       * 操作者极易读成"做完了"就离开，单据于是永远停在待执行。
       * 后端没有执行接口，所以还要说清下一步由谁做。
       */
      notice.value =
        decision === 'APPROVE'
          ? `审批单 ${row.approval_no} 已通过，但目标对象尚未变更；状态为「已通过·待执行」。执行由下游业务系统完成，本页不提供执行入口。`
          : `审批单 ${row.approval_no} 已驳回。`
      await onChanged()
    } catch (caught) {
      actionError.value = describeRequestError(caught)
    }
  }

  return {
    rows,
    loading,
    listError,
    actionError,
    notice,
    status,
    pendingExecute,
    load,
    decide
  }
}
