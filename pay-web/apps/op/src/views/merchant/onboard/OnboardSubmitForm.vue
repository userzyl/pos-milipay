<script setup lang="ts">
import { reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError, maskIdCard, maskSecret } from '@pos-web/shared'
import { submitSpOnboard, type SpOnboardResult } from '@/api/sp-onboard'

/**
 * ① 提交企业资质（需求 §5.1 A 路径第一步）。
 *
 * 三个设计点：
 * 1. **证件号与对公账号在提交前即脱敏**。字段本身以 `_mask` 结尾，页面不保留明文，
 *    提交后也不再回显——资质台账只需能核对末位，不需要在前端存全量。
 * 2. `path` 固定为 `'A'`，不是用户可选项。B 路径（自助试用）走服务端 `/partner/register`，
 *    在这里加一个切换开关会诱使商务用 A 的名义建试用号，前置审核就被绕过了。
 * 3. 提交成功后 **不停在 `PENDING` 就当交付完成**：明确告诉商务后面还有五步。
 */
const emit = defineEmits<{ done: [result: SpOnboardResult] }>()

const form = reactive({
  sp_name: '',
  license_no: '',
  legal_name: '',
  legal_id_no: '',
  business_scope: '',
  bank_account_name: '',
  bank_account_no: '',
  bank_name: '',
  contact_name: '',
  contact_mobile: ''
})

const errors = ref<readonly string[]>([])
const busy = ref(false)

/** 统一社会信用代码：18 位大写字母数字（不接受小写，避免同一主体两种写法）。 */
const LICENSE_PATTERN = /^[0-9A-HJ-NPQRTUWXY]{18}$/
/** 手机号：11 位、1 开头、第二位 3-9。 */
const MOBILE_PATTERN = /^1[3-9]\d{9}$/

function validate(): readonly string[] {
  const found: string[] = []
  if (!form.sp_name.trim()) found.push('企业名称必填')
  if (!LICENSE_PATTERN.test(form.license_no.trim().toUpperCase())) {
    found.push('统一社会信用代码须为 18 位大写字母数字（不含 I/O/S/V/Z）')
  }
  if (!form.legal_name.trim()) found.push('法人姓名必填')
  if (form.legal_id_no.trim().length < 15) found.push('法人证件号至少 15 位')
  if (!form.business_scope.trim()) found.push('经营范围必填：审核要判断申报类目是否落在经营范围内')
  if (!form.bank_account_name.trim()) found.push('对公账户名必填')
  if (form.bank_account_no.replace(/\s/g, '').length < 8) found.push('对公账号至少 8 位')
  if (!form.bank_name.trim()) found.push('开户行必填')
  if (!form.contact_name.trim()) found.push('联系人必填')
  if (!MOBILE_PATTERN.test(form.contact_mobile.trim())) found.push('联系人手机号须为 11 位中国大陆号码')
  return found
}

async function submit(): Promise<void> {
  errors.value = validate()
  if (errors.value.length > 0) return
  busy.value = true
  try {
    const result = await submitSpOnboard(
      {
        sp_name: form.sp_name.trim(),
        license_no: form.license_no.trim().toUpperCase(),
        legal_name: form.legal_name.trim(),
        // 脱敏后上送：页面与网络请求都不携带证件/账号明文。
        legal_id_mask: maskIdCard(form.legal_id_no.trim()),
        business_scope: form.business_scope.trim(),
        bank_account_name: form.bank_account_name.trim(),
        bank_account_mask: maskSecret(form.bank_account_no.replace(/\s/g, '')),
        bank_name: form.bank_name.trim(),
        contact_name: form.contact_name.trim(),
        contact_mobile: form.contact_mobile.trim(),
        path: 'A'
      },
      createIdempotencyKey()
    )
    emit('done', result)
  } catch (caught) {
    errors.value = [describeRequestError(caught)]
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <form class="onboard-form" @submit.prevent="submit">
    <p class="onboard-form__note">
      资质只用于主体真实性核验与经营范围判断。<strong>证件号与对公账号在提交前即脱敏</strong>，
      页面不保留明文，后续也只会显示前 4 后 4。
    </p>

    <div class="onboard-form__grid">
      <label class="field">
        <span>企业名称 *</span>
        <input v-model="form.sp_name" placeholder="与营业执照完全一致" />
      </label>
      <label class="field">
        <span>统一社会信用代码 *</span>
        <input v-model="form.license_no" placeholder="18 位，如 91310000MA1K35QX8N" />
      </label>
      <label class="field">
        <span>法人姓名 *</span>
        <input v-model="form.legal_name" placeholder="营业执照上的法定代表人" />
      </label>
      <label class="field">
        <span>法人证件号 *</span>
        <input v-model="form.legal_id_no" placeholder="身份证号，提交时自动脱敏" />
      </label>
      <label class="field is-wide">
        <span>经营范围 *</span>
        <textarea
          v-model="form.business_scope"
          placeholder="执照原文经营范围。审核用它判断申报类目是否越界"
        />
      </label>
      <label class="field">
        <span>对公账户名 *</span>
        <input v-model="form.bank_account_name" placeholder="须与执照主体名称一致" />
      </label>
      <label class="field">
        <span>对公账号 *</span>
        <input v-model="form.bank_account_no" placeholder="提交时自动脱敏为 ****末四位" />
      </label>
      <label class="field">
        <span>开户行 *</span>
        <input v-model="form.bank_name" placeholder="如 招商银行上海分行" />
      </label>
      <label class="field">
        <span>联系人 *</span>
        <input v-model="form.contact_name" placeholder="商务对接人姓名" />
      </label>
      <label class="field">
        <span>联系人手机号 *</span>
        <input v-model="form.contact_mobile" placeholder="11 位手机号" />
      </label>
    </div>

    <ul v-if="errors.length > 0" class="onboard-form__errors" role="alert">
      <li v-for="item in errors" :key="item">{{ item }}</li>
    </ul>

    <div class="onboard-form__actions">
      <button type="submit" class="onboard-form__primary" :disabled="busy">
        {{ busy ? '提交中' : '提交资质并建号申请' }}
      </button>
      <span class="onboard-form__hint">
        提交后停在「待审核」，<strong>不等于已开通</strong>：还要过审核、分配号源、签合同与保证金，才能置启用。
      </span>
    </div>
  </form>
</template>

<style scoped>
.onboard-form__note {
  padding: 10px 12px;
  margin: 0 0 var(--space-4);
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.onboard-form__note strong {
  color: var(--ink-1);
}

.onboard-form__grid {
  display: grid;
  gap: var(--space-3) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
}

.onboard-form__grid .is-wide {
  grid-column: 1 / -1;
}

.onboard-form__errors {
  padding: 10px 12px 10px 28px;
  margin: var(--space-3) 0 0;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.onboard-form__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  margin-top: var(--space-4);
}

.onboard-form__primary {
  height: 34px;
  padding: 0 18px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.onboard-form__primary:disabled {
  background: var(--ink-4);
  cursor: not-allowed;
}

.onboard-form__hint {
  flex: 1 1 260px;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.6;
}

.onboard-form__hint strong {
  color: var(--warn);
}
</style>
