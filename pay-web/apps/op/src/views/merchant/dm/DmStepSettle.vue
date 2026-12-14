<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { formatFen } from '@pos-web/shared'

/**
 * ③ 独立结算配置（需求 §7.1.1 第三步）。
 *
 * 与间连共用结算组件，差异只在能力集与字段白名单——所以这里不重造结算引擎，
 * 只把直连必填的四项（周期 / 账户 / 发票 / 保证金）收齐。
 *
 * 权限（§7.1.5）：**平台运营不能改结算账户，需财务复核**。
 * 因此本组件把"结算账户"字段对运营角色渲染为只读回显，而不是可编辑输入框——
 * 与 H4「无权限整项不出现」一致：这里不出现的是"可编辑"，不是"数据"。
 */
const props = defineProps<{
  mchNo: string
  /** 建档时填写的结算账号（已掩码），供运营核对。 */
  settleAccountMask: string
  /** 是否具备结算配置写权限（财务岗）。 */
  canWriteSettle: boolean
}>()
defineEmits<{ done: [note: string] }>()

const form = reactive({
  settle_cycle: 'T1',
  invoice_info: '',
  deposit_required: false,
  /** 单位：分。整数，禁止乘除换算（H2）。 */
  deposit_fen: '0'
})

const busy = ref(false)
const actionError = ref('')
const notice = ref('')

const depositFen = computed(() => Number(form.deposit_fen || '0'))

const depositError = computed(() => {
  if (!form.deposit_required) return ''
  if (!Number.isInteger(depositFen.value) || depositFen.value <= 0) {
    return '选择「需要保证金」时，保证金金额必须是大于 0 的整数分。'
  }
  return ''
})

const missing = computed(() => {
  const gaps: string[] = []
  if (!form.settle_cycle) gaps.push('结算周期')
  if (!form.invoice_info.trim()) gaps.push('发票信息')
  return gaps
})

const canSubmit = computed(
  () =>
    !busy.value &&
    props.canWriteSettle &&
    missing.value.length === 0 &&
    depositError.value === ''
)

/**
 * 后端实测没有 /v1/admin/dm/settle-config；按 L3515 本步骤已从建档抽屉移除。
 * 组件文件保留备后端补齐后接回，但这里不再持有任何会发往不存在端点的调用。
 */
function submit(): void {
  actionError.value = '后端暂无独立结算配置端点，本步骤已停用，不会发起请求。'
}
</script>

<template>
  <section class="step">
    <header class="step__head">
      <h3 class="step__title">第 3 步 · 独立结算配置</h3>
      <p class="step__hint">
        缺失后果：<strong>能收款不能结算</strong>。未完成渠道签约时不能配置结算——
        这是「不允许先开通后补签约」的落点。
      </p>
      <p class="step__target">商户号 {{ mchNo }}</p>
    </header>

    <div class="form-grid">
      <label class="field">
        <span>结算周期</span>
        <select v-model="form.settle_cycle">
          <option value="T0">T0（当日）</option>
          <option value="T1">T1（次日）</option>
          <option value="D1">D1（隔日）</option>
        </select>
      </label>

      <div class="field">
        <span>结算账户</span>
        <input :value="settleAccountMask || '—'" readonly aria-readonly="true" />
      </div>

      <label class="field">
        <span>发票信息</span>
        <input v-model="form.invoice_info" placeholder="开票主体与类型" />
      </label>

      <label class="field">
        <span>是否需要保证金</span>
        <select v-model="form.deposit_required">
          <option :value="false">不需要</option>
          <option :value="true">需要</option>
        </select>
      </label>

      <label v-if="form.deposit_required" class="field">
        <span>保证金金额（分）</span>
        <input v-model="form.deposit_fen" inputmode="numeric" placeholder="整数分" />
      </label>
    </div>

    <p v-if="form.deposit_required && depositError === ''" class="step__echo">
      保证金回显：{{ formatFen(depositFen) }}
    </p>

    <p v-if="!canWriteSettle" class="page__info">
      当前账号无「结算配置」写权限，本步骤的提交动作不出现。
      按 §7.1.5：结算配置、保证金、划付属<strong>平台财务</strong>职责，平台运营不能改结算账户（需财务复核）。
      请由财务岗完成本步。
    </p>

    <p class="step__note">
      结算账户变更走<strong>五项验真 + T+1 生效</strong>；变更当日划付仍用旧账户。
      本条不是提示，是账务事实：当天已生成的划付指令不会因账户变更而改收款方。
    </p>

    <p v-if="depositError" class="page__error" role="alert">{{ depositError }}</p>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <div v-if="canWriteSettle" class="pane__actions">
      <button type="button" class="button" :disabled="!canSubmit" @click="submit">
        {{ busy ? '保存中' : '保存结算配置并进入下一步' }}
      </button>
    </div>
  </section>
</template>

<style scoped>
.step__head {
  margin-bottom: var(--space-3);
}

.step__title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.step__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-body);
  line-height: 1.6;
}

.step__hint strong {
  color: var(--ink-2);
}

.step__target {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}

.step__echo {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.step__note {
  margin: var(--space-3) 0;
  padding: var(--space-2) var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.step__note strong {
  color: var(--ink-1);
}
</style>
