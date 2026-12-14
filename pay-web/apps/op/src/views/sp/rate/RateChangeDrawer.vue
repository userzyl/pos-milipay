<script setup lang="ts">
import { computed, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayDrawer } from '@pos-web/ui'
import {
  trialRateChange,
  type MerchantRateView,
  type RateTrialResult
} from '@/api/rate'
import { checkRateIdentity, formatBp } from '@/api/rate-rules'
import RateTrialStep from './RateTrialStep.vue'
import RateSubmitStep from './RateSubmitStep.vue'

/**
 * 调价五步（需求 §5.7.3）——试算 → 校验 → 审批 → 生效 → 快照。
 *
 * 为什么是抽屉而不是新页面：调价不产生独立任务上下文，关闭即弃（IA §0.1）；
 * 但它必须**五步可视**，因为"审批通过 ≠ 已生效"这条硬规则
 * 只在用户看到第 3 步与第 4 步是两个动作时才立得住。
 *
 * 责任边界：本组件只管前 3 步的编排与校验；第 4/5 步（生效、快照）由列表区的
 * 「在途调价」承担——那里才有版本号，凭证链条更短。
 */
const props = defineProps<{
  target: MerchantRateView | null
}>()

const emit = defineEmits<{
  close: []
  submitted: [notice: string]
}>()

const targetBp = ref('')
const basisNo = ref('')
const effectiveTime = ref<'IMMEDIATE' | 'NEXT_DAY'>('NEXT_DAY')
const urgent = ref(false)
const urgentReason = ref('')
const trial = ref<RateTrialResult | null>(null)
const actionError = ref('')
const actionNotice = ref('')
const busy = ref(false)

const open = computed(() => props.target !== null)

function reset(): void {
  targetBp.value = props.target ? String(props.target.rate_bp) : ''
  basisNo.value = ''
  effectiveTime.value = 'NEXT_DAY'
  urgent.value = false
  urgentReason.value = ''
  trial.value = null
  actionError.value = ''
  actionNotice.value = ''
}

/** 实时恒等式预览：输入即算，不等失焦。费率为整数 bp，不存在打字中间态的误判。 */
const liveIdentity = computed(() => {
  const value = Number(targetBp.value)
  if (!props.target || !Number.isInteger(value) || targetBp.value === '') return null
  return checkRateIdentity({
    mch_rate_bp: value,
    cost_bp: props.target.cost_bp,
    sp_profit_bp: props.target.sp_profit_bp,
    // 留存由前三项推导，因此恒等式必然成立；真正的拦截是区间与成本下限。
    platform_keep_bp: value - props.target.cost_bp - props.target.sp_profit_bp
  })
})

/** 区间越界：**拒绝**而非静默截断到边界（§5.7.5 硬规则：截断会让服务商误以为已生效）。 */
const rangeError = computed(() => {
  if (!props.target) return ''
  const value = Number(targetBp.value)
  if (!Number.isInteger(value) || targetBp.value === '') return '请填写整数 bp（万分比）'
  if (value < props.target.self_min_bp) {
    return `低于本商户可调下限 ${formatBp(props.target.self_min_bp)}：超出区间直接拒绝，不会截断到下限`
  }
  if (value > props.target.self_max_bp) {
    return `高于合同约定上限 ${formatBp(props.target.self_max_bp)}，请走平台审批`
  }
  if (value < props.target.min_cost_bp) {
    return `低于可用号源最低成本 ${formatBp(props.target.min_cost_bp)}，平台会亏钱`
  }
  return ''
})

const canTrialNow = computed(() => !busy.value && rangeError.value === '')

const canSubmitNow = computed(
  () =>
    !busy.value &&
    trial.value?.holds === true &&
    basisNo.value.trim().length > 0 &&
    rangeError.value === '' &&
    (!urgent.value || urgentReason.value.trim().length >= 4)
)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string'
        ? `（request_id：${caught.requestId}）`
        : ''
    return `${caught.message}${requestId}`
  }
  return '操作失败，请稍后重试'
}

function onOpenChange(isOpen: boolean): void {
  if (isOpen) reset()
}

async function runTrial(): Promise<void> {
  if (!props.target) return
  actionError.value = ''
  actionNotice.value = ''
  busy.value = true
  try {
    trial.value = await trialRateChange({
      target_type: 'MERCHANT',
      target_no: props.target.mch_no,
      target_rate_bp: Number(targetBp.value)
    })
    if (!trial.value.holds) actionError.value = trial.value.reason
  } catch (caught) {
    trial.value = null
    actionError.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}

async function submit(): Promise<void> {
  if (!props.target) return
  const target = props.target
  const rate = Number(targetBp.value)
  if (
    !window.confirm(
      `确认向 ${target.mch_name} 提交费率 ${formatBp(rate)} 的调价申请？\n` +
        '提交后进入审批。审批通过只代表允许执行，还需再执行一次「生效」才会对新订单生效。'
    )
  ) {
    return
  }
  actionError.value = ''
  busy.value = true
  try {
    const { submitRateChange } = await import('@/api/rate')
    const result = await submitRateChange(
      {
        target_type: 'MERCHANT',
        target_no: target.mch_no,
        target_rate_bp: rate,
        dimension: '商户',
        dimension_value: target.mch_name,
        basis_no: basisNo.value.trim(),
        effective_time: effectiveTime.value,
        urgent: urgent.value,
        ...(urgent.value ? { urgent_reason: urgentReason.value.trim() } : {})
      },
      createIdempotencyKey()
    )
    actionNotice.value = `${result.notice}（审批单 ${result.approval_no}）`
    trial.value = null
    emit('submitted', actionNotice.value)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <PayDrawer
    :open="open"
    :title="target ? `调价 · ${target.mch_name}` : '调价'"
    :subtitle="
      target
        ? `${target.mch_no} · ${target.sp_name} · 当前 ${target.rate_display} · 版本 ${target.version_no}`
        : ''
    "
    width="lg"
    @close="emit('close')"
    @vue:mounted="onOpenChange(true)"
  >
    <div v-if="target" class="steps">
      <RateTrialStep
        v-model:target-bp="targetBp"
        :target="target"
        :trial="trial"
        :live-identity="liveIdentity"
        :range-error="rangeError"
        :busy="busy"
        :can-trial="canTrialNow"
        @trial="runTrial"
      />

      <RateSubmitStep
        v-if="trial?.holds"
        v-model:basis-no="basisNo"
        v-model:effective-time="effectiveTime"
        v-model:urgent="urgent"
        v-model:urgent-reason="urgentReason"
        :busy="busy"
        :can-submit="canSubmitNow"
        @submit="submit"
      />

      <section class="step is-note">
        <h4 class="step__title">
          <span class="step__no">4</span>生效与快照
          <span class="step__hint">历史订单不重算</span>
        </h4>
        <div class="step__body">
          <p class="note">
            生效后，<strong>新订单</strong>按下单时刻取新费率快照计费；
            <strong>历史订单金额不变</strong>，调价不重算任何历史订单。
            回滚不是删除新版本，而是生成一个把值改回旧值的新版本，版本链完整可审计。
          </p>
          <p v-if="target?.has_pending" class="field-error" role="alert">
            ! 该商户已存在待生效版本，再次提交会被拒绝——两个待生效版本不允许并存。
          </p>
        </div>
      </section>

      <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
      <p v-if="actionNotice" class="page__info" role="status">{{ actionNotice }}</p>
    </div>
  </PayDrawer>
</template>

<style scoped>
.steps {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.step {
  padding: var(--space-3) var(--space-4) var(--space-4);
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.step.is-note {
  background: transparent;
  border: 1px dashed var(--border-strong);
}

.step__title {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  margin: 0 0 var(--space-3);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label);
}

.step__no {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  background: var(--bg);
  border-radius: var(--radius-pill);
}

.step__hint {
  margin-left: auto;
  color: var(--ink-3);
  font-weight: 400;
  font-size: var(--text-label-sm);
}

.step__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  align-items: flex-start;
}

.note {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.8;
}

.note strong {
  color: var(--ink-1);
  font-weight: 600;
}

.field-error {
  margin: 0;
  color: var(--down);
  font-size: var(--text-label-sm);
  line-height: 1.65;
}
</style>
