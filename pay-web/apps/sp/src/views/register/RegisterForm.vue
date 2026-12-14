<script setup lang="ts">
import { ref } from 'vue'
import { describeRequestError } from '@pos-web/shared'
import {
  submitTrialRegister,
  type TrialRegisterPayload,
  type TrialStatus
} from '@/api/partner-onboard'

/**
 * ① 自助注册表单（需求 §5.1.1 第①、②步的资料收集）。
 *
 * 界面必须让注册者事先知道三件事，否则提交后才撞墙：
 * 1. **同一主体只能注册一次**（按信用代码查重），且被拒时不告知原账号归属人；
 * 2. **试用期不能收真钱**，只能走沙箱与测试号源；
 * 3. 试用不含分账 / 白标 / 批量导出。
 *
 * 校验在前端先做一遍只为省一次往返；服务端（fixtures）仍会按信用代码查重 ——
 * 前端拦的是笔误，后端拦的是绕过。
 */
const emit = defineEmits<{
  done: [status: TrialStatus]
  fail: [message: string]
}>()

const form = ref<TrialRegisterPayload>({
  sp_name: '',
  license_no: '',
  legal_name: '',
  contact_mobile: '',
  email: '',
  category_scope: ''
})

const errors = ref<readonly string[]>([])
const busy = ref(false)

const LICENSE_PATTERN = /^[0-9A-HJ-NPQRTUWXY]{18}$/
const MOBILE_PATTERN = /^1[3-9]\d{9}$/
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/

function validate(): readonly string[] {
  const found: string[] = []
  const value = form.value
  if (!value.sp_name.trim()) found.push('企业名称必填：与营业执照完全一致')
  if (!LICENSE_PATTERN.test(value.license_no.trim().toUpperCase())) {
    found.push('统一社会信用代码须为 18 位大写字母数字（不含 I/O/S/V/Z）')
  }
  if (!value.legal_name.trim()) found.push('法定代表人姓名必填')
  if (!MOBILE_PATTERN.test(value.contact_mobile.trim())) {
    found.push('手机号须为 11 位中国大陆号码，用于接收验证码与到期提醒')
  }
  if (!EMAIL_PATTERN.test(value.email.trim())) found.push('邮箱格式不正确，用于接收开通通知与账单')
  if (!value.category_scope.trim()) found.push('主营类目必填：类目须落在执照经营范围内')
  return found
}

async function submit(): Promise<void> {
  errors.value = validate()
  if (errors.value.length > 0) return
  busy.value = true
  try {
    const value = form.value
    const result = await submitTrialRegister(
      {
        sp_name: value.sp_name.trim(),
        license_no: value.license_no.trim().toUpperCase(),
        legal_name: value.legal_name.trim(),
        contact_mobile: value.contact_mobile.trim(),
        email: value.email.trim(),
        category_scope: value.category_scope.trim()
      },
      `idem_register_${Date.now().toString(36)}`
    )
    emit('done', result)
  } catch (caught) {
    emit('fail', describeRequestError(caught))
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <form class="reg" @submit.prevent="submit">
    <div class="reg__grid">
      <label class="field">
        <span>企业名称 *</span>
        <input v-model="form.sp_name" placeholder="与营业执照完全一致" autocomplete="organization" />
      </label>
      <label class="field">
        <span>统一社会信用代码 *</span>
        <input
          v-model="form.license_no"
          placeholder="18 位，如 91310000MA1K35QX8N"
          autocomplete="off"
        />
      </label>
      <label class="field">
        <span>法定代表人 *</span>
        <input v-model="form.legal_name" placeholder="执照上的法定代表人姓名" autocomplete="name" />
      </label>
      <label class="field">
        <span>手机号 *</span>
        <input v-model="form.contact_mobile" placeholder="11 位手机号，接收验证码" autocomplete="tel" />
      </label>
      <label class="field">
        <span>邮箱 *</span>
        <input v-model="form.email" placeholder="接收开通通知与账单" autocomplete="email" />
      </label>
      <label class="field">
        <span>主营类目 *</span>
        <input v-model="form.category_scope" placeholder="如 餐饮服务 / 零售百货" />
      </label>
    </div>

    <ul v-if="errors.length > 0" class="reg__errors" role="alert">
      <li v-for="item in errors" :key="item">{{ item }}</li>
    </ul>

    <div class="reg__actions">
      <button type="submit" class="reg__primary" :disabled="busy">
        {{ busy ? '提交中' : '提交注册并开通试用' }}
      </button>
      <span class="reg__foot">
        提交后进入主体初筛与制裁/PEP 初筛；通过即建租户并置「试用」。
      </span>
    </div>
  </form>
</template>

<style scoped>
.reg__grid {
  display: grid;
  gap: var(--space-3) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
}

.reg__errors {
  padding: 10px 12px 10px 28px;
  margin: var(--space-3) 0 0;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.reg__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  margin-top: var(--space-4);
}

.reg__primary {
  height: 36px;
  padding: 0 20px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.reg__primary:disabled {
  background: var(--ink-4);
  cursor: not-allowed;
}

.reg__foot {
  flex: 1 1 260px;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.6;
}
</style>
