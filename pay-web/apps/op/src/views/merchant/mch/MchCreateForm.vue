<script setup lang="ts">
import { computed } from 'vue'
import { maskMobile } from '@pos-web/shared'
import { FORBIDDEN_CATEGORIES, isLicenseNoFormat } from '@/api/mch-create'

/**
 * 建档表单（`MchCreatePanel` 子组件，§6.3 第 ① 步字段）。
 *
 * 表单只收第 ① 步需要的字段，**不出现**渠道商户号、费率、结算账户等——
 * 那些属于 ②–⑦ 步，在这一屏放出来会让人以为可以一次填完，进而以为建档即开通。
 */
const form = defineModel<{
  sp_no: string
  mch_name: string
  license_no: string
  legal_name: string
  contact_name: string
  contact_mobile: string
  category_code: string
}>({ required: true })

const props = defineProps<{
  /** 可选的归属服务商（间连必须有服务商，与直连固定 0 相反）。 */
  spOptions: readonly { readonly sp_no: string; readonly sp_name: string }[]
}>()

const licenseError = computed(() => {
  const value = form.value.license_no.trim()
  if (value === '') return ''
  return isLicenseNoFormat(value) ? '' : '统一社会信用代码应为 18 位数字/大写字母'
})

const forbiddenHit = computed(() =>
  FORBIDDEN_CATEGORIES.find((item) => item.code === form.value.category_code.trim())
)
</script>

<template>
  <div>
    <div class="form-grid">
      <label class="field">
        <span>归属服务商</span>
        <select v-model="form.sp_no">
          <option value="">请选择服务商</option>
          <option v-for="sp in props.spOptions" :key="sp.sp_no" :value="sp.sp_no">
            {{ sp.sp_no }} · {{ sp.sp_name }}
          </option>
        </select>
      </label>

      <label class="field">
        <span>商户名称</span>
        <input v-model="form.mch_name" placeholder="营业执照名称全称" />
      </label>

      <label class="field">
        <span>统一社会信用代码</span>
        <input v-model="form.license_no" placeholder="18 位" />
      </label>

      <label class="field">
        <span>法人姓名</span>
        <input v-model="form.legal_name" />
      </label>

      <label class="field">
        <span>联系人</span>
        <input v-model="form.contact_name" />
      </label>

      <label class="field">
        <span>联系人手机号</span>
        <input v-model="form.contact_mobile" inputmode="numeric" placeholder="11 位" />
      </label>

      <label class="field">
        <span>经营类目</span>
        <select v-model="form.category_code">
          <option value="">请选择类目</option>
          <option value="5812">5812 · 餐馆</option>
          <option value="5814">5814 · 快餐</option>
          <option value="5411">5411 · 超市</option>
          <option value="6513">6513 · 房产租赁</option>
          <option v-for="item in FORBIDDEN_CATEGORIES" :key="item.code" :value="item.code">
            {{ item.code }} · {{ item.name }}（禁入）
          </option>
        </select>
      </label>
    </div>

    <p v-if="licenseError" class="warn" role="alert">{{ licenseError }}</p>
    <p v-if="forbiddenHit" class="warn" role="alert">
      「{{ forbiddenHit.name }}」为禁入类目：{{ forbiddenHit.reason }}。提交会被拒绝，不能警告后放行。
    </p>
    <p v-if="form.contact_mobile" class="echo">
      掩码回显：{{ maskMobile(form.contact_mobile) }}（敏感字段一律掩码）
    </p>
  </div>
</template>

<style scoped>
.warn {
  margin: var(--space-2) 0 0;
  color: var(--down);
  font-size: var(--text-label);
  line-height: 1.6;
}

.echo {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
