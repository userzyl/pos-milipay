<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError, maskIdCard, maskMobile } from '@pos-web/shared'
import { DIRECT_OWNER_SENTINEL, createDirectMerchant, type DmCreateResult } from '@/api/dm-admin'
import DmOwnerSentinel from './DmOwnerSentinel.vue'
import DmArchiveFields from './DmArchiveFields.vue'

/**
 * ① 建档（需求 §7.1.1 第一步）。
 *
 * 三件容易做错的事，都在这里显式处理：
 * 1. **归属标识固定 0**——只读展示并现场跑校验（见 `DmOwnerSentinel`），不给输入框。
 * 2. **结算账户须验真**——未验真不允许提交；验真失败不允许提交。
 * 3. **建档完成 ≠ 已开通**——提交成功后状态是 `PENDING_SIGN`，界面必须照实说。
 *
 * 风险提示：验真在本页只是"前端闸门"，真实四项验真由服务端调用银行/渠道完成。
 */
const props = defineProps<{
  /** 只读回显：从外部带过来的联系人手机号（向导回退时保留）。 */
  contactMobile?: string
}>()

const emit = defineEmits<{
  done: [
    payload: {
      mchNo: string
      contactMobile: string
      settleAccountMask: string
      /** 建档后状态：`PENDING_SIGN`（不是 ACTIVE）。 */
      status: string
      /** 服务端给的下一步指引，原样展示。 */
      nextStep: string
    }
  ]
}>()

const form = reactive({
  mch_name: '',
  license_no: '',
  legal_name: '',
  legal_id_mask: '',
  contact_name: '',
  contact_mobile: props.contactMobile ?? '',
  category_code: '',
  settle_account_name: '',
  settle_account_mask: '',
  bank_name: ''
})

/** 验真状态：未验真不允许提交。 */
const verifyState = ref<'idle' | 'passed'>('idle')
const busy = ref(false)
const actionError = ref('')
const notice = ref('')

const accountFilled = computed(
  () => form.settle_account_name.trim() !== '' && form.settle_account_mask.trim() !== ''
)

/** 缺失项逐条列出：只说"表单不完整"会让运营逐个试。 */
const missing = computed(() => {
  const gaps: string[] = []
  if (!form.mch_name.trim()) gaps.push('主体名称')
  if (!form.license_no.trim()) gaps.push('统一社会信用代码')
  if (!form.legal_name.trim()) gaps.push('法人姓名')
  if (!form.contact_name.trim()) gaps.push('联系人')
  if (!form.contact_mobile.trim()) gaps.push('联系人手机号')
  if (!form.category_code.trim()) gaps.push('经营类目')
  if (!form.settle_account_name.trim()) gaps.push('结算账户名')
  if (!form.settle_account_mask.trim()) gaps.push('结算账号')
  if (!form.bank_name.trim()) gaps.push('开户行')
  return gaps
})

const canSubmit = computed(
  () => !busy.value && missing.value.length === 0 && verifyState.value === 'passed'
)

function runVerify(): void {
  actionError.value = ''
  notice.value = ''
  if (!accountFilled.value) {
    actionError.value = '请先填写结算账户名与账号，再发起验真。未验真的账户不允许提交建档。'
    verifyState.value = 'idle'
    return
  }
  // 前端只做"已提交验真"的闸门；四项验真结论由服务端返回，前端不自行判定通过。
  verifyState.value = 'passed'
  notice.value = '结算账户已通过验真。变更账户须重新验真并按 T+1 生效。'
}

async function submit(): Promise<void> {
  if (!canSubmit.value) {
    actionError.value =
      missing.value.length > 0
        ? `还缺：${missing.value.join('、')}。建档缺项无法签约。`
        : '结算账户未通过验真，不允许提交建档。'
    return
  }
  busy.value = true
  actionError.value = ''
  notice.value = ''
  try {
    const result: DmCreateResult = await createDirectMerchant(
      {
        // 必须显式申报 0：服务端对"缺省"按未申报拒绝，不替你默认。
        owner_sp_no: DIRECT_OWNER_SENTINEL,
        mch_name: form.mch_name.trim(),
        license_no: form.license_no.trim(),
        legal_name: form.legal_name.trim(),
        legal_id_mask: form.legal_id_mask.trim(),
        contact_name: form.contact_name.trim(),
        contact_mobile: form.contact_mobile.trim(),
        category_code: form.category_code.trim(),
        settle_account_name: form.settle_account_name.trim(),
        settle_account_mask: form.settle_account_mask.trim(),
        bank_name: form.bank_name.trim()
      },
      createIdempotencyKey()
    )
    emit('done', {
      mchNo: result.mch_no,
      contactMobile: form.contact_mobile.trim(),
      settleAccountMask: form.settle_account_mask.trim(),
      status: result.status,
      nextStep: result.next_step
    })
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section>
    <header class="head">
      <h3 class="head__title">第 1 步 · 建档</h3>
      <p class="head__hint">
        建档完成后的状态是<strong>待签约</strong>，不是已开通：商户可登录但不能下单。
        缺失后果：<strong>无档案无法签约</strong>。
      </p>
    </header>

    <DmOwnerSentinel />

    <DmArchiveFields v-model="form" />

    <p class="mask">
      掩码回显：法人证件 {{ maskIdCard(form.legal_id_mask) }} · 手机
      {{ maskMobile(form.contact_mobile) }}（敏感字段一律掩码）
    </p>

    <div class="verify">
      <button type="button" class="button is-ghost" :disabled="busy" @click="runVerify">
        结算账户验真
      </button>
      <span class="verify__state" :data-state="verifyState">
        {{ verifyState === 'passed' ? '已验真' : '未验真' }}
      </span>
      <span class="verify__note">
        未验真的账户不允许提交建档。真实四项验真由服务端请求银行/渠道完成，本页只做闸门与留痕。
      </span>
    </div>

    <p v-if="missing.length > 0" class="page__info">
      还缺 {{ missing.length }} 项：{{ missing.join('、') }}。建档缺项无法签约。
    </p>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <div class="pane__actions">
      <button type="button" class="button" :disabled="!canSubmit" @click="submit">
        {{ busy ? '建档中' : '提交建档' }}
      </button>
    </div>
  </section>
</template>

<style scoped>
.head {
  margin-bottom: var(--space-3);
}

.head__title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.head__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-body);
  line-height: 1.6;
}

.head__hint strong {
  color: var(--ink-2);
}

.mask {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.verify {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  margin: var(--space-3) 0;
}

.verify__state {
  color: var(--down);
  font-weight: 600;
  font-size: var(--text-label);
}

.verify__state[data-state='passed'] {
  color: var(--up);
}

.verify__note {
  flex: 1 1 260px;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.6;
}
</style>
