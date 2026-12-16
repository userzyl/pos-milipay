<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayPageState, PayStatusTag, PayModal } from '@pos-web/ui'
import { fetchDmProfile, submitDmProfile, updateDmProfile, type DmProfile } from '@/api/dm'
import { session } from '@/stores/instance'

/** P-DM-05 直连商户资料（dm.profile.read）；编辑 + 提交变更。 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('dm.profile.read')
const canUpdate = auth.can('dm.profile.update') && !readonly
const canSubmit = auth.can('dm.profile.submit') && !readonly

const profile = ref<DmProfile | null>(null)
const loading = ref(false)
const error = ref('')
const actionError = ref('')
const saving = ref(false)
const editOpen = ref(false)
const submitInfo = ref('')
const form = reactive({ mch_name: '', category_code: '' })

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

function applyProfile(value: DmProfile): void {
  profile.value = value
  form.mch_name = value.mch_name
  form.category_code = value.category_code
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    applyProfile(await fetchDmProfile())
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
    applyProfile(
      await updateDmProfile(
        { mch_name: form.mch_name.trim(), category_code: form.category_code.trim() },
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

async function submit(): Promise<void> {
  if (!window.confirm('确认提交直连商户资料变更？')) return
  actionError.value = ''
  try {
    const result = await submitDmProfile(createIdempotencyKey())
    submitInfo.value = `变更单 ${result.change_no} 已提交（${result.status}）`
  } catch (caught) {
    actionError.value = errorOf(caught)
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
      <p class="page__hint">只编辑本直连商户；不显示服务商层级与成本。</p>
      <button v-if="canUpdate || canSubmit" type="button" class="primary-button" @click="editOpen = true">编辑资料</button>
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
          <span>进件步骤</span><strong>{{ profile.apply_step || '—' }}</strong>
        </div>
        <div>
          <span>进件状态</span><strong>{{ profile.apply_status || '—' }}</strong>
        </div>
      </section>

      <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
      <p v-if="submitInfo" class="page__info">{{ submitInfo }}</p>

      <PayModal
        :open="editOpen"
        title="编辑商户资料"
        width="md"
        @close="editOpen = false"
      >
      <form class="profile-form" @submit.prevent="save">
        <label class="field"
          ><span>商户名称</span><input v-model="form.mch_name" :disabled="!canUpdate"
        /></label>
        <label class="field"
          ><span>类目</span><input v-model="form.category_code" :disabled="!canUpdate"
        /></label>
        <div class="actions">
          <button v-if="canUpdate" type="submit" class="primary-button" :disabled="saving">
            {{ saving ? '保存中' : '保存' }}
          </button>
          <button v-if="canSubmit" type="button" class="secondary-button" @click="submit">
            提交变更
          </button>
        </div>
      </form>
      </PayModal>
    </template>
  </section>
</template>

<style scoped>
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
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 12px;
  font-size: 13px;
}

.field input {
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--pay-color-border);
  border-radius: var(--pay-radius);
}

.actions {
  display: flex;
  gap: 8px;
}

.primary-button,
.secondary-button {
  padding: 6px 16px;
  border-radius: var(--pay-radius);
  cursor: pointer;
}

.primary-button {
  color: var(--on-accent);
  background: var(--pay-color-primary);
  border: 0;
}

.primary-button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.secondary-button {
  color: var(--pay-color-primary);
  background: var(--bg);
  border: 1px solid var(--pay-color-primary);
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
