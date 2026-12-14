<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { PayPageState, PayStatusTag } from '@pos-web/ui'
import {
  DISPOSITION_TEXT,
  fetchMchRiskDispositions,
  type MchRiskDisposition
} from '@/api/compliance'
import { formatDateTime } from '@pos-web/shared'
import { session } from '@/stores/instance'

/**
 * P-MC-15 风险处置查看（需求 §12.3 四项联动）。
 *
 * 商户端**只读**：处置由平台风控发起，商户能看"为什么被限制、限制到什么时候、怎么解除"，
 * 但不能自己解除——否则等于让被处置方自己撤处置。
 *
 * 每一条都必须给全三件事，缺一条就会被问"我到底怎么了"：
 * 1. **影响什么**（哪项能力被限制）不是只给处置类型
 * 2. **为什么**（对应哪条风控规则/原因）
 * 3. **到什么时候 / 怎么解除**
 */
const auth = session().auth
const canRead = auth.can('mch.risk.read')

const rows = ref<readonly MchRiskDisposition[]>([])
const loading = ref(false)
const error = ref('')

const state = computed(() => {
  if (!canRead) return 'forbidden' as const
  if (loading.value) return 'loading' as const
  if (error.value) return 'error' as const
  return rows.value.length === 0 ? ('empty' as const) : ('ready' as const)
})

const activeCount = computed(() => rows.value.filter((row) => row.status === 'ACTIVE').length)

function meta(type: string) {
  return DISPOSITION_TEXT[type] ?? { label: type, effect: '影响范围未知，请联系客服确认' }
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '加载失败，请稍后重试'
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    rows.value = await fetchMchRiskDispositions()
  } catch (caught) {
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
      <h1 class="page__title">风险处置</h1>
      <p class="page__hint">
        处置由平台风控发起，本页只读。每条都会写清「影响了什么、为什么、到什么时候」；如有异议请提交工单申诉。
      </p>
    </header>

    <PayPageState v-if="state === 'loading'" state="loading" />
    <PayPageState
      v-else-if="state === 'forbidden'"
      state="forbidden"
      description="当前账号没有查看风险处置的权限，所以这里不显示任何处置记录。这不代表你没有处置，请联系商户管理员开通「风险查看」权限。"
    />
    <PayPageState v-else-if="state === 'error'" state="error" :description="error" @retry="load" />
    <PayPageState
      v-else-if="state === 'empty'"
      state="empty"
      :description="`当前没有任何风险处置记录，${activeCount === 0 ? '账户处于正常状态，所有收款与结算能力均可用。' : ''}`"
    />

    <template v-else>
      <p class="summary">
        共 {{ rows.length }} 条处置记录，其中 <strong>{{ activeCount }}</strong> 条正在生效。
        生效中的限制会立刻影响对应能力，解除后立即恢复。
      </p>

      <ul class="list">
        <li
          v-for="row in rows"
          :key="row.disposition_no"
          class="card"
          :class="row.status === 'ACTIVE' ? 'is-active' : 'is-released'"
        >
          <header class="card__head">
            <div class="card__title">
              <strong>{{ meta(row.disposition_type).label }}</strong>
              <PayStatusTag :code="row.status" kind="disposition" />
            </div>
            <span class="card__no">{{ row.disposition_no }}</span>
          </header>

          <dl class="card__facts">
            <div class="fact">
              <dt>影响了什么</dt>
              <dd>{{ row.impact }}</dd>
            </div>
            <div class="fact">
              <dt>为什么</dt>
              <dd>{{ row.reason }}</dd>
            </div>
            <div class="fact">
              <dt>有效期</dt>
              <dd class="mono">{{ formatDateTime(row.effective_from) }} → {{ formatDateTime(row.effective_to) }}</dd>
            </div>
            <div class="fact">
              <dt>发起方</dt>
              <dd>{{ row.operator }}</dd>
            </div>
          </dl>

          <p class="card__effect">
            <span class="card__effect-label">这项限制的含义：</span>{{ meta(row.disposition_type).effect }}
          </p>
        </li>
      </ul>
    </template>
  </section>
</template>

<style scoped>
.summary {
  margin: 0 0 14px;
  color: var(--ink-2);
  font-size: var(--text-body);
}

.summary strong {
  color: var(--warn);
  font-variant-numeric: tabular-nums;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.card {
  padding: 14px 16px 16px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-left: 3px solid var(--border-strong);
  border-radius: var(--radius-md);
}

.card.is-active {
  border-left-color: var(--warn);
}

.card.is-released {
  border-left-color: var(--up);
}

.card__head {
  display: flex;
  gap: 12px;
  align-items: baseline;
  justify-content: space-between;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.card__title {
  display: flex;
  gap: 10px;
  align-items: center;
  color: var(--ink-1);
  font-size: var(--text-section);
}

.card__no {
  color: var(--ink-3);
  font-size: var(--text-label);
  font-family: var(--font-mono);
}

.card__facts {
  display: grid;
  gap: 10px 20px;
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  margin: 12px 0 0;
}

.fact {
  margin: 0;
}

.fact dt {
  margin-bottom: 2px;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.fact dd {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.mono {
  font-family: var(--font-mono);
  font-variant-numeric: tabular-nums;
}

.card__effect {
  margin: 12px 0 0;
  padding: 8px 10px;
  color: var(--ink-2);
  font-size: var(--text-label);
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.card__effect-label {
  color: var(--ink-3);
}
</style>
