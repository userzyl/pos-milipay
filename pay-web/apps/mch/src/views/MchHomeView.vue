<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { formatDateTime } from '@pos-web/shared'
import { PayAmount, PayPageState } from '@pos-web/ui'
import { fetchMchAnnouncements, fetchMchHome, type MchAnnouncement, type MchHome } from '@/api/mch'
import { session } from '@/stores/instance'

/** P-MC-01 商户首页（mch.home.read）；只看本商户，并展示平台对本商户发布的公告。 */
const auth = session().auth
const canPage = auth.can('mch.home.read')
const canNotice = auth.can('mch.announcement.read')
const home = ref<MchHome | null>(null)
const loading = ref(false)
const error = ref('')
const notices = useList<MchAnnouncement>(fetchMchAnnouncements)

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
    home.value = await fetchMchHome()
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
      <h1 class="page__title">经营概览</h1>
      <p class="page__hint">只看本商户今日交易、异常与待结算。</p>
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
        <span class="notices__meta"> 仅展示已发布给本商户的公告，过期自动下架 </span>
      </header>
      <ul v-if="notices.rows.value.length > 0" class="notices__list">
        <li v-for="item in notices.rows.value" :key="item.ann_no" class="notices__item">
          <span class="notices__text">{{ item.title }}</span>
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
  margin-bottom: 20px;
}

.page__hint {
  margin: 0;
  color: var(--pay-color-text-secondary);
  font-size: 12px;
}

.cards {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
}

.card {
  padding: 18px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

/* 首卡跨列放大：一眼先看今日交易额，而不是四块等权重的白方块 */
.card:first-child {
  grid-column: span 2;
  background: linear-gradient(180deg, var(--panel-2) 0%, var(--bg) 72%);
}

.card__title {
  margin: 0 0 8px;
  color: var(--pay-color-text-secondary);
  font-weight: 500;
  font-size: var(--text-label);
  letter-spacing: 0.04em;
}

.card__value {
  font-size: 24px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.01em;
}

.card:first-child .card__value {
  font-size: var(--text-kpi);
  letter-spacing: -0.02em;
}

@media (width <= 720px) {
  .card:first-child {
    grid-column: span 1;
  }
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

.notices__text {
  color: var(--ink-1);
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
