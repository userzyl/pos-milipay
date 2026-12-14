<script setup lang="ts">
/**
 * 建档表单字段（`DmStepArchive` 子组件）。
 *
 * 抽出来的唯一理由是行数（H5）：建档要收 10 个字段，
 * 与它同屏的还有归属标识校验、验真闸门、缺失项清单——合在一起会超 300 行。
 * 字段本身没有业务判断，判断全部留在父组件，避免"两处都在算缺哪些项"。
 */
const form = defineModel<{
  mch_name: string
  license_no: string
  legal_name: string
  legal_id_mask: string
  contact_name: string
  contact_mobile: string
  category_code: string
  settle_account_name: string
  settle_account_mask: string
  bank_name: string
}>({ required: true })
</script>

<template>
  <div class="form-grid">
    <label class="field">
      <span>主体名称</span>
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
      <span>法人证件号</span>
      <input v-model="form.legal_id_mask" placeholder="展示时掩码" />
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
      <input v-model="form.category_code" placeholder="类目编码" />
    </label>
    <label class="field">
      <span>结算账户名</span>
      <input v-model="form.settle_account_name" />
    </label>
    <label class="field">
      <span>结算账号</span>
      <input v-model="form.settle_account_mask" inputmode="numeric" />
    </label>
    <label class="field">
      <span>开户行</span>
      <input v-model="form.bank_name" />
    </label>
  </div>
</template>
