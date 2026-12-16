<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, statusLabel } from '@pos-web/shared'
import { PayPageState, PayStatusTag, PayModal } from '@pos-web/ui'
import { fetchMchGeneralProfile, fetchMchProfile, saveMchChange, updateMchProfile, type MchProfile } from '@/api/mch'
import { session } from '@/stores/instance'

/** P-MC-12 商户资料；只更新白名单字段，提交变更落变更单，进件状态只读。 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('mch.profile.read')
const canUpdate = auth.can('mch.profile.update') && !readonly
const canChange = auth.can('mch.entity.write') && !readonly

const profile = ref<MchProfile | null>(null)
const loading = ref(false)
const error = ref('')
const actionError = ref('')
const saving = ref(false)
const editOpen = ref(false)
const changeOpen = ref(false)
const changeInfo = ref('')
const form = reactive({
  mch_name: '',
  category_code: '',
  contact_name: '',
  contact_phone: '',
  address: '',
  business_hours: '',
  remark: ''
})
const changeForm = reactive({
  change_type: 'SUBJECT',
  material_doc_ref: '',
  rate_version_no: ''
})

const CHANGE_TYPES = ['SUBJECT', 'SETTLE_ACCOUNT', 'RATE', 'STORE']

const state = computed(() => {
  if (!canRead) return 'forbidden'
  if (loading.value) return 'loading'
  if (error.value) return 'error'
  return profile.value ? 'ready' : 'empty'
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

function applyProfile(value: MchProfile): void {
  profile.value = value
  form.mch_name = value.mch_name
  form.category_code = value.category_code
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const [value, general] = await Promise.all([fetchMchProfile(), fetchMchGeneralProfile()])
    applyProfile(value)
    form.contact_name = general.contact_name ?? ''
    form.contact_phone = general.contact_phone ?? ''
    form.address = general.address ?? ''
    form.business_hours = general.business_hours ?? ''
    form.remark = general.remark ?? ''
  } catch (caught) {
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

async function save(): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    // 主体信息（名称/类目）不在通用编辑里提交：服务端会拒绝并要求走变更单（§6.11.1）。
    applyProfile(
      await updateMchProfile(
        {
          contact_name: form.contact_name.trim(),
          contact_phone: form.contact_phone.trim(),
          address: form.address.trim(),
          business_hours: form.business_hours.trim(),
          remark: form.remark.trim()
        },
        createIdempotencyKey()
      )
    )
    editOpen.value = false
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function submitChange(): Promise<void> {
  if (!profile.value) return
  if (!changeForm.material_doc_ref.trim()) {
    actionError.value = '材料引用必填'
    return
  }
  saving.value = true
  actionError.value = ''
  try {
    await saveMchChange(
      {
        mchNo: profile.value.mch_no,
        changeType: changeForm.change_type,
        materialDocRef: changeForm.material_doc_ref.trim(),
        rateVersionNo: changeForm.rate_version_no.trim(),
        status: 'PENDING'
      },
      createIdempotencyKey()
    )
    changeInfo.value = '变更单已提交，待审核'
    changeForm.material_doc_ref = ''
    changeForm.rate_version_no = ''
    changeOpen.value = false
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">商户资料</h1>
      <p class="page__hint">只更新名称/类目白名单字段；提交变更落变更单，进件步骤与状态只读。</p>
      <div class="header-actions">
        <button v-if="canUpdate" type="button" class="primary-button" @click="editOpen = true">编辑基础资料</button>
        <button v-if="canChange" type="button" class="secondary-button" @click="changeOpen = true">提交变更单</button>
      </div>
    </header>

    <PayPageState v-if="state !== 'ready'" :state="state" :description="error" @retry="load" />

    <template v-else>
      <section v-if="profile" class="summary">
        <div>
          <span>商户号</span><strong>{{ profile.mch_no }}</strong>
        </div>
        <div>
          <span>商户名称</span><strong>{{ profile.mch_name }}</strong>
        </div>
        <div>
          <span>入口模式</span><strong>{{ profile.entry_mode }}</strong>
        </div>
        <div>
          <span>类目</span><strong>{{ profile.category_code }}</strong>
        </div>
        <div>
          <span>状态</span>
          <PayStatusTag kind="merchant" :code="profile.status" />
        </div>
        <div>
          <span>进件单号</span><strong>{{ profile.apply_no || '—' }}</strong>
        </div>
        <div>
          <span>进件步骤</span><strong>{{ profile.apply_step || '—' }}</strong>
        </div>
        <div>
          <span>进件状态</span><strong>{{ profile.apply_status || '—' }}</strong>
        </div>
      </section>

      <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
      <p v-if="changeInfo" class="page__info">{{ changeInfo }}</p>

      <PayModal
        :open="editOpen"
        title="编辑基础资料"
        width="md"
        @close="editOpen = false"
      >
      <form class="profile-form" @submit.prevent="save">
        
        <label class="field"
          ><span>商户名称（主体信息，走变更单）</span><input v-model="form.mch_name" disabled
        /></label>
        <label class="field"
          ><span>类目（主体信息，走变更单）</span><input v-model="form.category_code" disabled
        /></label>
        <label class="field"
          ><span>联系人</span><input v-model="form.contact_name" :disabled="!canUpdate"
        /></label>
        <label class="field"
          ><span>联系电话</span><input v-model="form.contact_phone" :disabled="!canUpdate"
        /></label>
        <label class="field"
          ><span>经营地址</span><input v-model="form.address" :disabled="!canUpdate"
        /></label>
        <label class="field"
          ><span>经营时间</span><input v-model="form.business_hours" :disabled="!canUpdate"
        /></label>
        <label class="field"
          ><span>备注</span><input v-model="form.remark" :disabled="!canUpdate"
        /></label>
        <button v-if="canUpdate" type="submit" class="primary-button" :disabled="saving">
          保存
        </button>
      </form>
      </PayModal>

      <PayModal
        :open="changeOpen"
        title="提交变更单"
        width="md"
        @close="changeOpen = false"
      >
      <form v-if="canChange" class="profile-form" @submit.prevent="submitChange">
        
        <label class="field">
          <span>变更类型</span>
          <select v-model="changeForm.change_type">
            <option v-for="item in CHANGE_TYPES" :key="item" :value="item">{{ statusLabel('changeType', item) }}</option>
          </select>
        </label>
        <label class="field"
          ><span>材料引用</span><input v-model="changeForm.material_doc_ref"
        /></label>
        <label class="field"
          ><span>费率版本号</span><input v-model="changeForm.rate_version_no"
        /></label>
        <button type="submit" class="primary-button" :disabled="saving">提交变更</button>
      </form>
      </PayModal>
    </template>
  </section>
</template>

<style scoped>
.header-actions { display: flex; gap: 8px; }
.page__header {
  margin-bottom: 16px;
}

.summary {
  display: grid;
  gap: 12px 24px;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.summary div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.summary span {
  color: var(--pay-color-text-secondary);
  font-size: 13px;
}

.profile-form {
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.form-title {
  margin: 0 0 12px;
  font-size: 16px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 12px;
  font-size: 13px;
}

.field input,
.field select {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.primary-button {
  padding: 6px 16px;
  color: var(--on-accent);
  background: var(--pay-color-primary);
  border: 0;
  border-radius: var(--pay-radius);
  cursor: pointer;
}

.primary-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.page__info {
  padding: 8px 12px;
  margin: 0 0 16px;
  color: var(--info);
  background: var(--info-soft);
  border: 1px solid var(--info-border);
  border-radius: var(--pay-radius);
}
</style>
