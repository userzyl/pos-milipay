import { ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import {
  applyPartnerMerchant,
  changePartnerMerchant,
  fetchPartnerMerchantDetail,
  reviewPartnerMerchant,
  type PartnerApplyPayload,
  type PartnerChangePayload,
  type PartnerMchView
} from '@/api/partner'

export interface PartnerMerchantActionOptions {
  readonly canApply: boolean
  readonly canReview: boolean
  readonly canChange: boolean
  readonly reload: () => Promise<void>
}

/** P-SP-02 详情/审核/代进件/变更状态与提交；页面只负责列表与布局。 */
export function usePartnerMerchantActions(options: PartnerMerchantActionOptions) {
  const detail = ref<PartnerMchView | null>(null)
  const detailLoading = ref(false)
  const actionError = ref('')
  const formMode = ref<'apply' | 'change' | null>(null)
  const saving = ref(false)

  function errorOf(caught: unknown): string {
    if (caught instanceof Error) {
      const requestId =
        'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
      return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
    }
    return '操作失败，请稍后重试'
  }

  async function openDetail(row: Record<string, unknown>): Promise<void> {
    detailLoading.value = true
    actionError.value = ''
    try {
      detail.value = await fetchPartnerMerchantDetail(String(row['mch_no'] ?? ''))
    } catch (caught) {
      actionError.value = errorOf(caught)
    } finally {
      detailLoading.value = false
    }
  }

  function canReviewRow(row: Record<string, unknown>): boolean {
    const status = String(row['apply_status'] ?? '')
    return (
      options.canReview &&
      Boolean(row['apply_no']) &&
      (status === 'PENDING' || status === 'APPROVING')
    )
  }

  async function review(
    row: Record<string, unknown>,
    decision: 'APPROVE' | 'REJECT'
  ): Promise<void> {
    const applyNo = String(row['apply_no'] ?? '')
    let reason = ''
    if (decision === 'REJECT') {
      const input = window.prompt(`驳回进件 ${applyNo}，请填写原因`)
      if (!input?.trim()) return
      reason = input.trim()
    } else if (!window.confirm(`确认通过进件 ${applyNo}？`)) {
      return
    }
    actionError.value = ''
    try {
      await reviewPartnerMerchant({ apply_no: applyNo, decision, reason }, createIdempotencyKey())
      await options.reload()
    } catch (caught) {
      actionError.value = errorOf(caught)
    }
  }

  async function submitForm(payload: PartnerApplyPayload | PartnerChangePayload): Promise<void> {
    saving.value = true
    actionError.value = ''
    try {
      if (formMode.value === 'apply') {
        await applyPartnerMerchant(payload as PartnerApplyPayload, createIdempotencyKey())
      } else if (formMode.value === 'change') {
        await changePartnerMerchant(payload as PartnerChangePayload, createIdempotencyKey())
      }
      formMode.value = null
      await options.reload()
    } catch (caught) {
      actionError.value = errorOf(caught)
    } finally {
      saving.value = false
    }
  }

  return {
    detail,
    detailLoading,
    actionError,
    formMode,
    saving,
    openDetail,
    canReviewRow,
    review,
    submitForm
  }
}
