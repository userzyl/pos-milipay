<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { createIdempotencyKey, formatDateTime } from '@pos-web/shared'
import { PayStatusTag, PayModal } from '@pos-web/ui'
import {
  submitPartnerProfile,
  updatePartnerProfile,
  type PartnerProfileSubmit,
  type PartnerSpView
} from '@/api/partner'
import { session } from '@/stores/instance'

/** 子页一：服务商资料（原 P-SP-10 主体），编辑 + 提交审核。 */
const props = defineProps<{ profile: PartnerSpView }>()
const emit = defineEmits<{ saved: [profile: PartnerSpView] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canUpdate = auth.can('sp.profile.update') && !readonly
const canSubmit = auth.can('sp.profile.submit') && !readonly

const form = reactive({
  sp_name: props.profile.sp_name,
  contact_mobile_mask: props.profile.contact_mobile_mask ?? ''
})
const saving = ref(false)
const editOpen = ref(false)
const actionError = ref('')
const submitResult = ref<PartnerProfileSubmit | null>(null)

watch(
  () => props.profile,
  (value) => {
    form.sp_name = value.sp_name
    form.contact_mobile_mask = value.contact_mobile_mask ?? ''
  }
)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function save(): Promise<void> {
  saving.value = true
  actionError.value = ''
  try {
    const value = await updatePartnerProfile(
      { sp_name: form.sp_name.trim(), contact_mobile_mask: form.contact_mobile_mask.trim() },
      createIdempotencyKey()
    )
    emit('saved', value)
    editOpen.value = false
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

async function submit(): Promise<void> {
  if (!window.confirm('确认提交服务商资料审核？')) return
  actionError.value = ''
  try {
    submitResult.value = await submitPartnerProfile(createIdempotencyKey())
  } catch (caught) {
    actionError.value = errorOf(caught)
  }
}
</script>

<template>
  <div>
    <section class="summary">
      <div>
        <span>服务商号</span><strong>{{ profile.sp_no }}</strong>
      </div>
      <div>
        <span>服务商名称</span><strong>{{ profile.sp_name }}</strong>
      </div>
      <div>
        <span>租户</span><strong>{{ profile.tenant_id }}</strong>
      </div>
      <div>
        <span>状态</span>
        <PayStatusTag kind="serviceProvider" :code="profile.status" />
      </div>
      <div>
        <span>代理层级</span><strong>{{ profile.agent_level }}</strong>
      </div>
      <div>
        <span>联系人手机</span><strong>{{ profile.contact_mobile_mask || '—' }}</strong>
      </div>
    </section>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <div v-if="canUpdate || canSubmit" class="profile-actions">
      <button type="button" class="button" @click="editOpen = true">编辑资料</button>
    </div>
    <p v-if="submitResult" class="page__info">
      已提交审核：{{ submitResult.submit_status }}（{{
        formatDateTime(submitResult.submitted_at)
      }}）
    </p>

    <PayModal
      :open="editOpen"
      title="编辑服务商资料"
      width="md"
      @close="editOpen = false"
    >
    <form class="profile-form" @submit.prevent="save">
      <label class="field">
        <span>服务商名称</span>
        <input v-model="form.sp_name" :disabled="!canUpdate" />
      </label>
      <label class="field">
        <span>联系人手机（脱敏）</span>
        <input v-model="form.contact_mobile_mask" :disabled="!canUpdate" />
      </label>
      <div class="actions">
        <button v-if="canUpdate" type="submit" class="button" :disabled="saving">
          {{ saving ? '保存中' : '保存' }}
        </button>
        <button v-if="canSubmit" type="button" class="button is-ghost" @click="submit">
          提交审核
        </button>
      </div>
    </form>
    </PayModal>
  </div>
</template>

<style scoped>
.summary {
  display: grid;
  gap: 12px 24px;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.summary div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.summary span {
  color: var(--ink-3);
  font-size: 13px;
}

.profile-form {
  padding: 16px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.field {
  margin-bottom: 12px;
}

.actions {
  display: flex;
  gap: 8px;
}
</style>
