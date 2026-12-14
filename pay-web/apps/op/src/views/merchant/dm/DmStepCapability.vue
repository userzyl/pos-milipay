<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { combineGaps, combineReady, type CombinePreconditions } from '@/api/dm-admin'
import DmCombineGates from './DmCombineGates.vue'

/**
 * ④ 能力开通（需求 §7.1.1 第四步）。
 *
 * 合单是**仅直连可用**的能力，也是唯一被四前置锁住的：协议允许、渠道支持、风控通过、
 * 独立结算已配置。四者缺一，界面必须列出缺哪几条并禁止开启——
 * 需求验收第 4 条（停用前列在途合单）与这里是一对：开错了后面停不掉。
 *
 * 哪两条前置是"页面真的知道"的，见 `DmCombineGates` 的注释：渠道与风控结论不在本页，
 * 必须由运营显式确认，不由前端猜 true。
 */
const props = defineProps<{
  mchNo: string
  /** ② 是否已完成签约（未签约不得开任何能力）。 */
  signed: boolean
  /** ③ 是否已配置独立结算。 */
  settleConfigured: boolean
  /** 是否具备能力写权限。 */
  canWrite: boolean
}>()
defineEmits<{ done: [note: string] }>()

const caps = ref({ combine_pay: false, split_pay: false, refund: true, recon: true })

/** 外部结论的运营确认：默认未确认，必须显式勾上。 */
const attestation = ref({ channel_supports: false, risk_clear: false })

const busy = ref(false)
const actionError = ref('')
const notice = ref('')

const preconditions = computed<CombinePreconditions>(() => ({
  protocol_signed: props.signed,
  channel_supports: attestation.value.channel_supports,
  risk_clear: attestation.value.risk_clear,
  settle_configured: props.settleConfigured
}))

const combineOk = computed(() => combineReady(preconditions.value))
const gaps = computed(() => combineGaps(preconditions.value))

/**
 * 缺口补齐后必须清掉上一条"合单四前置未满足"。
 *
 * 不清会出真事：运营先点合单被拒（提示缺渠道/风控），随后去勾上两条确认，
 * 那条旧错误仍挂在页面上——他会以为还是开不了，反复点开关。
 * 实测踩到过，所以四前置一旦成立就清提示。
 */
watch(combineOk, (ok) => {
  if (ok && actionError.value.includes('合单四前置未满足')) actionError.value = ''
})

/** 未签约时所有能力都不能开——「先开通后补签约」被硬拒。 */
const blockedBySign = computed(() => !props.signed)

const canSubmit = computed(() => !busy.value && props.canWrite && !blockedBySign.value)

function toggleCombine(): void {
  if (combineOk.value) {
    caps.value.combine_pay = !caps.value.combine_pay
    return
  }
  // 四前置不满足时不允许打开，且把缺口逐条打出来。
  caps.value.combine_pay = false
  actionError.value = `合单四前置未满足：${gaps.value.join('、')}。缺口不补齐前不能开启。`
}

/**
 * 后端实测没有 /v1/admin/dm/capability；按 L3515 本步骤已从建档抽屉移除。
 * 组件文件保留备后端补齐后接回，但这里不再持有任何会发往不存在端点的调用。
 */
function submit(): void {
  actionError.value = '后端暂不存在能力开通端点，本步骤已停用，不会发起请求。'
}
</script>

<template>
  <section>
    <header class="head">
      <h3 class="head__title">第 4 步 · 能力开通</h3>
      <p class="head__hint">
        缺失后果：<strong>对应能力不可用</strong>。四项能力各自独立，可只开需要的。
      </p>
      <p class="head__target">商户号 {{ mchNo }}</p>
    </header>

    <p v-if="blockedBySign" class="page__error" role="alert">
      未完成渠道签约，不能开通任何能力。允许先开通后补签约，会让商户在无协议状态下产生交易。
    </p>

    <DmCombineGates
      v-model:attestation="attestation"
      :value="preconditions"
      :can-write="canWrite"
    />

    <ul class="caps">
      <li class="caps__item">
        <label class="caps__row">
          <input
            type="checkbox"
            :checked="caps.combine_pay"
            :disabled="!canWrite || blockedBySign"
            @change="toggleCombine"
          />
          <span class="caps__name">合单</span>
          <span class="caps__meta">仅直连可用；开启后停用主体前必须先关闭合单</span>
        </label>
      </li>
      <li class="caps__item">
        <label class="caps__row">
          <input v-model="caps.split_pay" type="checkbox" :disabled="!canWrite || blockedBySign" />
          <span class="caps__name">分账</span>
          <span class="caps__meta">按协议执行，无 30% 硬顶，须协议明确写明</span>
        </label>
        <p v-if="caps.split_pay" class="caps__warn">
          开启前请确认协议已明确分账比例与接收方；协议未写明时分账会被渠道拒绝。
        </p>
      </li>
      <li class="caps__item">
        <label class="caps__row">
          <input v-model="caps.refund" type="checkbox" :disabled="!canWrite || blockedBySign" />
          <span class="caps__name">退款</span>
          <span class="caps__meta">停用后仍保留，属「永不停四件事」之一</span>
        </label>
      </li>
      <li class="caps__item">
        <label class="caps__row">
          <input v-model="caps.recon" type="checkbox" :disabled="!canWrite || blockedBySign" />
          <span class="caps__name">对账</span>
          <span class="caps__meta">停用后仍保留，属「永不停四件事」之一</span>
        </label>
      </li>
    </ul>

    <p class="note">
      预授权为预留能力，本期不做，因此此处不出现该开关——不提供"点了报未开通"的入口。
    </p>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <div v-if="canWrite" class="pane__actions">
      <button type="button" class="button" :disabled="!canSubmit" @click="submit">
        {{ busy ? '保存中' : '保存能力配置并进入下一步' }}
      </button>
    </div>
    <p v-else class="page__info">当前账号无能力配置写权限，提交动作不出现。</p>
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
  color: var(--warn);
}

.head__target {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}

.caps {
  margin: var(--space-3) 0;
  padding: 0;
  list-style: none;
}

.caps__item {
  padding: var(--space-3) 0;
  border-bottom: 1px solid var(--border);
}

.caps__item:last-child {
  border-bottom: 0;
}

.caps__row {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}

.caps__name {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.caps__meta {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.caps__warn {
  margin: 6px 0 0 24px;
  color: var(--warn);
  font-size: var(--text-label);
  line-height: 1.6;
}

.note {
  margin: var(--space-3) 0;
  padding: var(--space-2) var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}
</style>
