<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { formatDate } from '@pos-web/shared'

/**
 * ② 渠道签约（需求 §7.1.1 第二步）。
 *
 * 这条最容易和间连混淆：直连填的是**自有商户号**，不是子商户号报备。
 * 若把这里做成"报备子商户号"，后续所有交易都会报"商户不存在"。
 *
 * 硬规则 2：**不允许先开通后补签约**。所以这一步不做"跳过"按钮，
 * 也不允许在未完成时进入 ③（跳过判定在向导壳里做，这里只负责说清后果）。
 */
defineProps<{ mchNo: string }>()
defineEmits<{ done: [note: string] }>()

const form = reactive({
  own_mch_no: '',
  protocol_version: '',
  sign_subject: '',
  effective_from: '',
  effective_to: ''
})

const busy = ref(false)
const actionError = ref('')
const notice = ref('')

const missing = computed(() => {
  const gaps: string[] = []
  if (!form.own_mch_no.trim()) gaps.push('自有商户号')
  if (!form.protocol_version.trim()) gaps.push('协议版本')
  if (!form.sign_subject.trim()) gaps.push('签约主体')
  if (!form.effective_from) gaps.push('生效日')
  if (!form.effective_to) gaps.push('到期日')
  return gaps
})

const dateError = computed(() => {
  if (!form.effective_from || !form.effective_to) return ''
  return form.effective_to <= form.effective_from
    ? '协议到期日必须晚于生效日；过期协议等于未签约。'
    : ''
})

const canSubmit = computed(
  () => !busy.value && missing.value.length === 0 && dateError.value === ''
)

/**
 * 后端实测没有 /v1/admin/dm/sign；按 L3515 本步骤已从建档抽屉移除。
 * 组件文件保留备后端补齐后接回，但这里不再持有任何会发往不存在端点的调用。
 */
function submit(): void {
  actionError.value = '后端暂无渠道签约端点，本步骤已停用，不会发起请求。'
}
</script>

<template>
  <section class="step">
    <header class="step__head">
      <h3 class="step__title">第 2 步 · 渠道签约</h3>
      <p class="step__hint">
        填<strong>自有商户号</strong>，不是子商户号报备。缺失后果：<strong>有档案也发不出交易</strong>。
        未签约前商户可登录但不能下单，下单返回「未签约」而不是「系统异常」——
        所以这一步不提供「跳过」。
      </p>
      <p class="step__target">商户号 {{ mchNo }}</p>
    </header>

    <div class="form-grid">
      <label class="field">
        <span>自有商户号</span>
        <input v-model="form.own_mch_no" placeholder="渠道侧本商户自己的商户号" />
      </label>
      <label class="field">
        <span>协议版本</span>
        <input v-model="form.protocol_version" placeholder="如 v2026-07" />
      </label>
      <label class="field">
        <span>签约主体</span>
        <input v-model="form.sign_subject" placeholder="与建档主体名称一致" />
      </label>
      <label class="field">
        <span>协议生效日</span>
        <input v-model="form.effective_from" type="date" />
      </label>
      <label class="field">
        <span>协议到期日</span>
        <input v-model="form.effective_to" type="date" />
      </label>
    </div>

    <p v-if="form.effective_from" class="step__echo">
      回显：{{ formatDate(form.effective_from) }} 至 {{ formatDate(form.effective_to) }}
    </p>

    <p class="step__note">
      换商户号 = <strong>重新签约</strong>，不允许原地改；历史交易按原商户号追溯。
      这一点在第 ③ 步之后无法回头，请核对后再提交。
    </p>

    <p v-if="dateError" class="page__error" role="alert">{{ dateError }}</p>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <div class="pane__actions">
      <button type="button" class="button" :disabled="!canSubmit" @click="submit">
        {{ busy ? '签约中' : '完成签约并进入下一步' }}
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
  color: var(--warn);
}
</style>
