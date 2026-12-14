<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { PayAmount, PayPageState } from '@pos-web/ui'
import { fetchDmHome, type DmHome } from '@/api/dm'
import { session } from '@/stores/instance'

/** P-DM-01 直连首页（dm.home.read）；只看本直连商户。 */
const auth = session().auth
const canPage = auth.can('dm.home.read')
const home = ref<DmHome | null>(null)
const loading = ref(false)
const error = ref('')

const state = computed(() => {
  if (!canPage) return 'forbidden'
  if (loading.value) return 'loading'
  if (error.value) return error.value.includes('权限') ? 'forbidden' : 'error'
  return home.value ? 'ready' : 'empty'
})

const cards = computed(() => {
  const value = home.value
  if (!value) return []
  return [
    { key: 'amount', label: '今日交易额', amountFen: value.today_amount_fen },
    { key: 'count', label: '今日笔数', value: String(value.today_count) },
    { key: 'abnormal', label: '异常待处理', value: String(value.abnormal_pending) },
    { key: 'settle', label: '待结算', amountFen: value.pending_settle_fen }
  ]
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '加载失败，请稍后重试'
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    home.value = await fetchDmHome()
  } catch (caught) {
    home.value = null
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">经营概览</h1>
      <p class="page__hint">只看本直连商户；不显示服务商层级、成本与路由规则。</p>
    </header>

    <PayPageState v-if="state !== 'ready'" :state="state" :description="error" @retry="load" />

    <div v-else class="cards">
      <article v-for="card in cards" :key="card.key" class="card">
        <h2 class="card__title">{{ card.label }}</h2>
        <PayAmount
          v-if="card.amountFen !== undefined"
          class="card__value"
          :amount-fen="card.amountFen"
        />
        <strong v-else class="card__value">{{ card.value }}</strong>
      </article>
    </div>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}

.cards {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
}

.card {
  padding: 16px;
  background: var(--bg);
  border-radius: var(--pay-radius);
}

.card__title {
  margin: 0 0 8px;
  color: var(--pay-color-text-secondary);
  font-weight: 500;
  font-size: 13px;
}

.card__value {
  font-size: 24px;
  font-variant-numeric: tabular-nums;
}
</style>
