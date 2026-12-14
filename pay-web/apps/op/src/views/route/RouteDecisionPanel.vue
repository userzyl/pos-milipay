<script setup lang="ts">
import { reactive, ref } from 'vue'
import { createRequestId } from '@pos-web/shared'
import { decideRoute, type RouteDecisionView } from '@/api/route'

/** 路由决策查询（route.decision.read）：只做查询，不写规则。 */
const form = reactive({
  tenant_id: '',
  mch_no: '',
  channel_code: '',
  scene: '',
  category_code: '',
  amount_fen: ''
})
const loading = ref(false)
const error = ref('')
const result = ref<RouteDecisionView | null>(null)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '决策查询失败，请稍后重试'
}

async function submit(): Promise<void> {
  const amount = Number(form.amount_fen)
  if (!form.tenant_id.trim() || !form.mch_no.trim() || !form.scene.trim()) {
    error.value = '租户、商户号、场景必填'
    return
  }
  if (!Number.isSafeInteger(amount) || amount <= 0) {
    error.value = '金额必须是大于 0 的整数分'
    return
  }
  loading.value = true
  error.value = ''
  result.value = null
  try {
    result.value = await decideRoute({
      tenant_id: form.tenant_id.trim(),
      mch_no: form.mch_no.trim(),
      channel_code: form.channel_code.trim(),
      scene: form.scene.trim(),
      category_code: form.category_code.trim(),
      amount_fen: amount,
      request_key: createRequestId()
    })
  } catch (caught) {
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="decision">
    <header class="decision__header">
      <h3>决策查询</h3>
      <p>只查询命中结果，不修改规则。</p>
    </header>
    <form class="decision__form" @submit.prevent="submit">
      <label class="field"><span>租户</span><input v-model="form.tenant_id" /></label>
      <label class="field"><span>商户号</span><input v-model="form.mch_no" /></label>
      <label class="field"><span>渠道</span><input v-model="form.channel_code" /></label>
      <label class="field"><span>场景</span><input v-model="form.scene" /></label>
      <label class="field"><span>类目</span><input v-model="form.category_code" /></label>
      <label class="field"
        ><span>金额（分）</span><input v-model="form.amount_fen" inputmode="numeric"
      /></label>
      <button type="submit" class="primary-button" :disabled="loading">
        {{ loading ? '查询中' : '查询决策' }}
      </button>
    </form>
    <p v-if="error" class="decision__error" role="alert">{{ error }}</p>
    <dl v-if="result" class="decision__result">
      <div>
        <dt>是否命中</dt>
        <dd>{{ result.ok ? '是' : '否' }}</dd>
      </div>
      <div>
        <dt>命中号源</dt>
        <dd>{{ result.selected_source || '—' }}</dd>
      </div>
      <div>
        <dt>命中渠道</dt>
        <dd>{{ result.selected_channel_code || '—' }}</dd>
      </div>
      <div>
        <dt>未命中原因</dt>
        <dd>{{ result.no_route_reason || '—' }}</dd>
      </div>
      <div>
        <dt>候选数</dt>
        <dd>{{ result.candidates.length }}</dd>
      </div>
      <div>
        <dt>总权重</dt>
        <dd>{{ result.total_weight }}</dd>
      </div>
      <div>
        <dt>耗时</dt>
        <dd>{{ result.elapsed_ms }} ms</dd>
      </div>
    </dl>
  </section>
</template>

<style scoped>
.decision {
  padding: 16px;
  margin-top: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.decision__header {
  margin-bottom: 12px;
}

.decision__header h3 {
  margin: 0 0 4px;
  font-size: 16px;
}

.decision__header p {
  margin: 0;
  color: var(--pay-color-text-secondary);
  font-size: 13px;
}

.decision__form {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
}

.field input {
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

.decision__error {
  padding: 8px 12px;
  margin: 12px 0 0;
  color: var(--pay-color-danger);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--pay-radius);
}

.decision__result {
  display: grid;
  gap: 8px 24px;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  margin: 12px 0 0;
}

.decision__result div {
  display: flex;
  gap: 8px;
}

.decision__result dt {
  color: var(--pay-color-text-secondary);
}

.decision__result dd {
  margin: 0;
}
</style>
