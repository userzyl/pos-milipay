<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { formatBp } from '@/api/rate-format'

/**
 * 自助调价表单（P-SP-14 的第二层子组件）。
 *
 * 后端 selfAdjust 收六字段：mch_tenant_id / mch_no / rate_bp / floor_bp / cap_bp / step_bp。
 * 费率列表端点不存在，无法代填区间，故六项全部由操作者按合同填写。
 *
 * 关键约束：**越界不做静默截断**（需求 §5.7.5）——这里与后端
 * RateIdentityValidator.checkSelfService 用同一套规则做前置提示：
 * rate ∈ [floor, cap]，且 rate % step === 0；真正的裁决永远在服务端。
 */
const props = defineProps<{
  busy: boolean
}>()

const emit = defineEmits<{
  submit: [
    payload: {
      mchTenantId: string
      mchNo: string
      rateBp: number
      floorBp: number
      capBp: number
      stepBp: number
    }
  ]
}>()

// 初值给一组常见的合同区间，操作者必须按自己合同改写，提交前逐项校验。
const form = reactive({
  mchTenantId: '',
  mchNo: '',
  rate: '',
  floor: '0',
  cap: '',
  step: '1'
})
const touched = ref(false)

function toInt(raw: string): number {
  const value = Number(raw.trim())
  return raw.trim() !== '' && Number.isInteger(value) ? value : NaN
}

const check = computed<{ ok: boolean; hint: string }>(() => {
  if (!form.mchTenantId.trim()) return { ok: false, hint: '请填写商户租户 ID（mch_tenant_id）' }
  if (!form.mchNo.trim()) return { ok: false, hint: '请填写商户号（mch_no）' }

  const rate = toInt(form.rate)
  const floor = toInt(form.floor)
  const cap = toInt(form.cap)
  const step = toInt(form.step)

  if (Number.isNaN(rate) || Number.isNaN(floor) || Number.isNaN(cap) || Number.isNaN(step)) {
    return { ok: false, hint: '费率、下限、上限、步长都必须是整数（单位万分之一 bp）' }
  }
  if (floor < 0 || cap <= floor) {
    return { ok: false, hint: '上限必须大于下限，且下限不得为负' }
  }
  if (step <= 0) {
    return { ok: false, hint: '步长必须为正整数（如 1 表示可按 1bp 调整）' }
  }
  if (rate < floor) {
    return { ok: false, hint: `低于最低可设费率 ${formatBp(floor)}（越界不会被截断，只会被拒绝）` }
  }
  if (rate > cap) {
    return { ok: false, hint: `高于合同最高费率 ${formatBp(cap)}（越界不会被截断，只会被拒绝）` }
  }
  if (rate % step !== 0) {
    return { ok: false, hint: `费率必须是 ${step}bp 的整数倍（如 ${Math.floor(rate / step) * step}）` }
  }
  return {
    ok: true,
    hint: `可提交 ${formatBp(rate)}（区间 ${formatBp(floor)}~${formatBp(cap)}，步长 ${step}bp）。生成新版本，历史订单不重算。`
  }
})

const canSubmit = computed(() => !props.busy && check.value.ok)

function submit(): void {
  touched.value = true
  if (!check.value.ok) return
  emit('submit', {
    mchTenantId: form.mchTenantId.trim(),
    mchNo: form.mchNo.trim(),
    rateBp: toInt(form.rate),
    floorBp: toInt(form.floor),
    capBp: toInt(form.cap),
    stepBp: toInt(form.step)
  })
}
</script>

<template>
  <form class="form" @submit.prevent="submit">
    <div class="grid">
      <label class="field">
        <span>商户租户 ID（mch_tenant_id）</span>
        <input v-model="form.mchTenantId" placeholder="例：t201" />
      </label>
      <label class="field">
        <span>商户号（mch_no）</span>
        <input v-model="form.mchNo" placeholder="例：M202600002" />
      </label>
    </div>

    <div class="grid">
      <label class="field">
        <span>目标费率（万分之一，38 = 0.38%）</span>
        <input v-model="form.rate" inputmode="numeric" placeholder="例如 36" />
      </label>
      <label class="field">
        <span>步长（step_bp，须为正整数）</span>
        <input v-model="form.step" inputmode="numeric" placeholder="例如 1" />
      </label>
    </div>

    <div class="grid">
      <label class="field">
        <span>合同下限（floor_bp）</span>
        <input v-model="form.floor" inputmode="numeric" placeholder="例如 30" />
      </label>
      <label class="field">
        <span>合同上限（cap_bp）</span>
        <input v-model="form.cap" inputmode="numeric" placeholder="例如 60" />
      </label>
    </div>

    <p v-if="touched || form.rate" class="check" :class="check.ok ? 'is-ok' : 'is-bad'">
      {{ check.hint }}
    </p>

    <div class="form__actions">
      <button type="submit" class="primary" :disabled="!canSubmit">
        {{ busy ? '提交中…' : '提交调价' }}
      </button>
    </div>
    <p class="hint">
      区间与步长来自你与平台签订的合同，请如实填写；服务端会按同样规则复核，越界直接拒绝。历史订单按原快照计费，金额不变。
    </p>
  </form>
</template>

<style scoped>
.form {
  padding: 14px;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.grid {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  margin-bottom: 10px;
}

.check {
  padding: 8px 10px;
  margin: 0 0 10px;
  font-size: var(--text-label);
  line-height: 1.6;
  border-radius: var(--radius-sm);
}

.check.is-ok {
  color: var(--up);
  background: var(--up-soft);
}

.check.is-bad {
  color: var(--warn);
  background: var(--warn-soft);
}

.form__actions {
  display: flex;
  gap: 10px;
}

.primary {
  height: 32px;
  padding: 0 16px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.primary:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}
</style>
