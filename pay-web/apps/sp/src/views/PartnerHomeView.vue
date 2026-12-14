<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { formatDateTime } from '@pos-web/shared'
import { PayAmount, PayPageState } from '@pos-web/ui'
import {
  fetchPartnerAnnouncements,
  fetchPartnerHome,
  type PartnerAnnouncement,
  type PartnerHome
} from '@/api/partner'
import { session } from '@/stores/instance'

/** P-SP-01 服务商首页（sp.home.read）；只展示本服务商聚合与平台公告。 */
const auth = session().auth
const canPage = auth.can('sp.home.read')
const canNotice = auth.can('sp.announcement.read')
const period = ref('')
const home = ref<PartnerHome | null>(null)
const loading = ref(false)
const error = ref('')
const notices = useList<PartnerAnnouncement>(fetchPartnerAnnouncements)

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
    { key: 'merchant', label: '名下商户', value: String(value.merchant_count) },
    { key: 'tradeAmount', label: '交易额', value: '', amountFen: value.trade_amount_fen },
    { key: 'tradeCount', label: '交易笔数', value: String(value.trade_count) },
    { key: 'abnormal', label: '异常待处理', value: String(value.abnormal_pending) },
    {
      key: 'profit',
      label: '待发分润',
      value: '',
      amountFen: value.profit_pending_fen
    },
    { key: 'profitCount', label: '待发分润笔数', value: String(value.profit_pending_count) }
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
    home.value = await fetchPartnerHome(period.value || undefined)
  } catch (caught) {
    home.value = null
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
  if (canNotice) void notices.load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">经营概览</h1>
        <p class="page__hint">只看本服务商名下商户；不展示渠道成本与路由规则。</p>
      </div>
      <form class="period" @submit.prevent="load">
        <label class="field">
          <span>账期</span>
          <input v-model="period" placeholder="YYYY-MM，空为当月" />
        </label>
        <button type="submit" class="primary-button" :disabled="loading">查询</button>
      </form>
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

    <section v-if="state === 'ready' && canNotice" class="notices">
      <header class="notices__header">
        <h2 class="notices__title">平台公告</h2>
        <span class="notices__meta">面向服务商的规则变更与结算通知</span>
      </header>
      <ul v-if="notices.rows.value.length > 0" class="notices__list">
        <li v-for="item in notices.rows.value" :key="item.ann_no" class="notices__item">
          <span>{{ item.title }}</span>
          <time class="notices__time">{{ formatDateTime(item.publish_at) }}</time>
        </li>
      </ul>
      <p v-else class="notices__empty">
        {{ notices.status.value === 'loading' ? '公告加载中' : '暂无公告' }}
      </p>
    </section>
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.period {
  display: flex;
  gap: 8px;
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

.notices {
  margin-top: 28px;
}

.notices__header {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 10px;
}

.notices__title {
  margin: 0;
  font-size: 16px;
}

.notices__meta {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.notices__list {
  margin: 0;
  padding: 0;
  list-style: none;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.notices__item {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 16px;
  font-size: var(--text-body);
  border-bottom: 1px solid var(--border);
}

.notices__item:last-child {
  border-bottom: 0;
}

.notices__time {
  flex: none;
  color: var(--ink-3);
  font-size: var(--text-label);
  font-variant-numeric: tabular-nums;
}

.notices__empty {
  margin: 0;
  padding: 14px 16px;
  color: var(--ink-3);
  font-size: var(--text-label);
  background: var(--panel-2);
  border-radius: var(--radius-md);
}
</style>
