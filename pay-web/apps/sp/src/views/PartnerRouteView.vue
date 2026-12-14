<script setup lang="ts">
import { reactive, ref } from 'vue'
import { createRequestId } from '@pos-web/shared'
import { PayPageState } from '@pos-web/ui'
import { partnerRouteView, type PartnerRouteDecision } from '@/api/partner'
import { session } from '@/stores/instance'

/**
 * P-SP-04 路由可见范围（sp.route.view）。
 *
 * 只返回本服务商名下商户的排序结果；不展示成本、权重、规则表达式或淘汰细节。
 */
const auth = session().auth
const canPage = auth.can('sp.route.view')
const form = reactive({
  mch_no: '',
  channel_code: '',
  scene: '',
  category_code: '',
  amount_fen: ''
})
const loading = ref(false)
const error = ref('')
const result = ref<PartnerRouteDecision | null>(null)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '查询失败，请稍后重试'
}

async function submit(): Promise<void> {
  const amount = Number(form.amount_fen)
  if (!form.mch_no.trim() || !form.scene.trim()) {
    error.value = '商户号与场景必填'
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
    result.value = await partnerRouteView({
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
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">路由可见范围</h1>
      <p class="page__hint">只查看自己号源的排序结果；不展示规则表达式、权重与成本。</p>
    </header>

    <PayPageState v-if="!canPage" state="forbidden" />
    <template v-else>
      <form class="route-form" @submit.prevent="submit">
        <label class="field"><span>商户号</span><input v-model="form.mch_no" /></label>
        <label class="field"><span>渠道</span><input v-model="form.channel_code" /></label>
        <label class="field"><span>场景</span><input v-model="form.scene" /></label>
        <label class="field"><span>类目</span><input v-model="form.category_code" /></label>
        <label class="field"
          ><span>金额（分）</span><input v-model="form.amount_fen" inputmode="numeric"
        /></label>
        <button type="submit" class="primary-button" :disabled="loading">
          {{ loading ? '查询中' : '查询' }}
        </button>
      </form>

      <p v-if="error" class="page__error" role="alert">{{ error }}</p>

      <section v-if="result" class="result">
        <h2 class="result__title">决策结果</h2>
        <dl class="result__list">
          <div>
            <dt>是否命中</dt>
            <dd>{{ result.ok ? '是' : '否' }}</dd>
          </div>
          <div>
            <dt>命中号源</dt>
            <dd>{{ result.selected_source_no || '—' }}</dd>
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
            <dt>耗时</dt>
            <dd>{{ result.elapsed_ms }} ms</dd>
          </div>
        </dl>
        <table v-if="result.candidates.length > 0" class="candidates">
          <thead>
            <tr>
              <th scope="col">候选号源</th>
              <th scope="col">渠道</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in result.candidates" :key="item.source_no">
              <td>{{ item.source_no }}</td>
              <td>{{ item.channel_code }}</td>
            </tr>
          </tbody>
        </table>
      </section>
    </template>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}

.route-form {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: flex-end;
  padding: 16px;
  margin-bottom: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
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

.result {
  padding: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.result__title {
  margin: 0 0 12px;
  font-size: 16px;
}

.result__list {
  display: grid;
  gap: 8px 24px;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  margin: 0 0 12px;
}

.result__list div {
  display: flex;
  gap: 8px;
}

.result__list dt {
  color: var(--pay-color-text-secondary);
}

.result__list dd {
  margin: 0;
}

.candidates {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.candidates th,
.candidates td {
  padding: 8px 12px;
  text-align: left;
  border-bottom: 1px solid var(--pay-color-border);
}

.candidates th {
  color: var(--pay-color-text-secondary);
  background: var(--panel-2);
}
</style>
