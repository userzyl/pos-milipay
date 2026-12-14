<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { maskMobile } from '@pos-web/shared'

/**
 * ⑤ 账号初始化（需求 §7.1.1 第五步）。
 *
 * 缺失后果原文：**无人可登录**。所以这一步不是"可选优化"——
 * 前面四步做完但没建管理员，商户侧连登录入口都进不去。
 *
 * 数据域固定 `DIRECT_MERCHANT`（§3.11.6），不提供其它选项：
 * 直连商户看服务商侧数据属数据域重叠，是隔离硬要求禁止的。
 */
const props = defineProps<{
  mchNo: string
  /** 建档时的联系人手机号，作为默认值。 */
  contactMobile: string
  canWrite: boolean
}>()
defineEmits<{ done: [accountNo: string, note: string] }>()

const form = reactive({
  login_name: '',
  contact_mobile: props.contactMobile || ''
})

const busy = ref(false)
const actionError = ref('')
const notice = ref('')
const accountNo = ref('')

const missing = computed(() => {
  const gaps: string[] = []
  if (!form.login_name.trim()) gaps.push('登录名')
  if (!form.contact_mobile.trim()) gaps.push('手机号')
  return gaps
})

const canSubmit = computed(() => !busy.value && props.canWrite && missing.value.length === 0)

/**
 * 后端实测没有 /v1/admin/dm/init-admin；按 L3515 本步骤已从建档抽屉移除。
 * 组件文件保留备后端补齐后接回，但这里不再持有任何会发往不存在端点的调用。
 */
function submit(): void {
  actionError.value = '后端暂无账号初始化端点，本步骤已停用，不会发起请求。'
}
</script>

<template>
  <section class="step">
    <header class="step__head">
      <h3 class="step__title">第 5 步 · 账号初始化</h3>
      <p class="step__hint">
        建管理员并授 <strong>DIRECT_MERCHANT</strong> 数据域。缺失后果：<strong>无人可登录</strong>。
      </p>
      <p class="step__target">商户号 {{ mchNo }}</p>
    </header>

    <div class="form-grid">
      <label class="field">
        <span>登录名</span>
        <input v-model="form.login_name" placeholder="商户侧管理员登录名" />
      </label>
      <label class="field">
        <span>手机号</span>
        <input v-model="form.contact_mobile" inputmode="numeric" placeholder="11 位" />
      </label>
      <div class="field">
        <span>数据域（固定）</span>
        <input value="DIRECT_MERCHANT" readonly aria-readonly="true" />
      </div>
    </div>

    <p class="step__mask">手机号掩码回显：{{ maskMobile(form.contact_mobile) }}</p>

    <p class="step__note">
      数据域固定为 <strong>DIRECT_MERCHANT</strong>，不可选其它值。
      直连商户看不到服务商侧任何数据，服务商也查不到直连商户——这不是字段隐藏，是数据域不重叠。
    </p>

    <p v-if="accountNo" class="page__info" role="status">
      账号已创建：{{ accountNo }}。请线下把初始密码交付给商户管理员，并提示首次登录须改密。
    </p>
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <div v-if="canWrite" class="pane__actions">
      <button type="button" class="button" :disabled="!canSubmit" @click="submit">
        {{ busy ? '创建中' : '创建管理员账号' }}
      </button>
    </div>
    <p v-else class="page__info">当前账号无账号初始化权限，提交动作不出现。</p>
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
  color: var(--warn);
}

.step__target {
  margin: 6px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}

.step__mask {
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
