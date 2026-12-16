import { PayModal } from '@pos-web/ui'
<script setup lang="ts">
import { reactive, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { submitBatchRate } from '@/api/rate'
import { formatBp } from '@/api/rate-rules'
import { session } from '@/stores/instance'

/**
 * 批量调价（需求 §5.7.6 第一段）。
 *
 * 唯一硬规则：**部分对象校验失败时整单拒绝**，不做"成功一部分"。
 * 这条规则在界面上必须能被感知，所以结果区明确写"其余 N 个也不生效"，
 * 而不是只报"3 个失败"——后者会让人以为其他 97 个成功了。
 */
const emit = defineEmits<{ refresh: [] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canBatch = auth.can('rate.version.batch') && !readonly

const draft = reactive({
  scope: 'SP_ALL' as 'SP_ALL' | 'CATEGORY_ALL',
  scopeValue: '',
  rateBp: '',
  basisNo: ''
})
const busy = ref(false)
const showForm = ref(false)
const actionError = ref('')
const actionNotice = ref('')

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string'
        ? `（request_id：${caught.requestId}）`
        : ''
    return `${caught.message}${requestId}`
  }
  return '操作失败，请稍后重试'
}

async function submit(): Promise<void> {
  const rate = Number(draft.rateBp)
  if (!Number.isInteger(rate) || draft.rateBp === '') {
    actionError.value = '目标费率必须是万分比整数（bp）'
    return
  }
  if (!draft.scopeValue.trim()) {
    actionError.value = `请填写${draft.scope === 'SP_ALL' ? '服务商编号' : '类目编码'}`
    return
  }
  if (!draft.basisNo.trim()) {
    actionError.value = '批量调价必须填写费率确认书编号'
    return
  }
  if (
    !window.confirm(
      `确认对「${draft.scopeValue.trim()}」下的全部商户发起批量调价 ${formatBp(rate)}？\n` +
        '任一商户校验失败将整单拒绝，不做"成功一部分"。'
    )
  ) {
    return
  }

  actionError.value = ''
  actionNotice.value = ''
  busy.value = true
  try {
    const result = await submitBatchRate(
      {
        scope: draft.scope,
        scope_value: draft.scopeValue.trim(),
        target_rate_bp: rate,
        basis_no: draft.basisNo.trim()
      },
      createIdempotencyKey()
    )
    actionNotice.value =
      `共 ${result.total} 个对象全部通过，已生成一张审批单 ${result.approval_no}。` +
      '整单原子：任一失败则全部不生效。'
    emit('refresh')
    showForm.value = false
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section v-if="canBatch" class="batch">
    <header class="batch__head">
      <h3 class="batch__title">批量调价</h3>
      <span class="batch__note">整单拒绝，不做部分成功</span>
      <button type="button" class="button" @click="showForm = true">发起批量调价</button>
    </header>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="actionNotice" class="page__info" role="status">{{ actionNotice }}</p>

    <PayModal
      :open="showForm"
      title="批量调价"
      subtitle="整单拒绝，不做部分成功"
      width="md"
      @close="showForm = false"
    >
      <div class="batch__fields">
        <label class="field">
          <span>批量范围</span>
          <select v-model="draft.scope">
            <option value="SP_ALL">某服务商下全部商户</option>
            <option value="CATEGORY_ALL">某类目全部商户</option>
          </select>
        </label>
        <label class="field">
          <span>{{ draft.scope === 'SP_ALL' ? '服务商编号' : '类目编码' }}</span>
          <input v-model="draft.scopeValue" placeholder="如 SP20260001 或 5812" />
        </label>
        <label class="field">
          <span>目标费率（bp）</span>
          <input v-model="draft.rateBp" inputmode="numeric" placeholder="如 36" />
        </label>
        <label class="field">
          <span>费率确认书编号</span>
          <input v-model="draft.basisNo" placeholder="如 FC-2026-1208" />
        </label>
      </div>
  
        <button type="button" class="button" :disabled="busy" @click="submit">
        {{ busy ? '提交中' : '发起批量调价' }}
      </button>
    </PayModal>
  </section>
</template>

<style scoped>
.batch {
  padding: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.batch__head {
  display: flex;
  gap: var(--space-3);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.batch__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.batch__note {
  color: var(--warn);
  font-size: var(--text-label-sm);
}

.batch__fields {
  display: grid;
  gap: var(--space-3) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  margin-bottom: var(--space-3);
}

.button {
  height: 32px;
  padding: 0 var(--space-4);
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}
</style>
