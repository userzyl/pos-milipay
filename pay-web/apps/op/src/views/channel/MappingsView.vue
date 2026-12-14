<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { usePagedList } from '@pos-web/access'
import { PayPageState, PayStatStrip, type PayStatItem } from '@pos-web/ui'
import { http } from '@/api/instance'
import { fetchChannels } from '@/api/channel'
import { MAPPING_RULES, type MappingRow } from '@/api/mapping'
import { session } from '@/stores/instance'
import MappingAnomalyPanel from './mapping/MappingAnomalyPanel.vue'
import MappingTable from './mapping/MappingTable.vue'
import { multiSubIdMerchants, platformNoHit, subMchOwnerCounts } from './mapping/mapping-anomaly'

/**
 * P-OP-20 进件与子商户号映射台账（需求 §4.13.5、AUD-03、AUD-10）。
 *
 * 这一页存在的唯一理由：**一商户一号是合规底线**。
 * 每笔交易上送的商户身份必须是该商户在渠道侧报备的真实子商户号，
 * 不得用平台号或服务商号代替（§1.6 红线 9、§4.11.7 红线 10）。
 *
 * 所以台账之外还要把两件事显式说出来：
 * ① 同一 `mch_no` 对应多个 `sub_mch_id` → 标红商户号列并给出串号后果；
 * ② 命中平台号特征 → 标红子商户号列并说明"资金会进平台账户"。
 *
 * 台账只读：映射由进件与报备产生，不允许在此页新增或改子商户号；
 * 变更只能走迁移 / 换绑或转签。
 */
const auth = session().auth
const canRead = auth.can('merchant.applyment.read')

const filters = reactive({ keyword: '', channel_name: '' })
const channels = ref<readonly string[]>([])

const paged = usePagedList<MappingRow>((query) =>
  http.getPage<MappingRow>('/v1/admin/channel/mappings', {
    ...query,
    keyword: filters.keyword || undefined,
    channel_name: filters.channel_name || undefined
  })
)
const { rows, total, page, pageSize, status, errorMessage, load, search, setPage } = paged

const multi = computed(() => multiSubIdMerchants(rows.value))
const ownerCounts = computed(() => subMchOwnerCounts(rows.value))

const stats = computed<readonly PayStatItem[]>(() => {
  const suspects = rows.value.filter((row) => platformNoHit(row.sub_mch_id)).length
  const noReceipt = rows.value.filter((row) => !row.receipt_no).length
  return [
    {
      label: '映射记录',
      value: String(total.value),
      unit: '条',
      hint: '台账只读：映射由进件与渠道报备产生，不可在页面新增'
    },
    {
      label: '一商户多号',
      value: String(multi.value.size),
      unit: '个商户',
      tone: multi.value.size > 0 ? ('down' as const) : ('neutral' as const),
      hint: '同一平台商户号对应多个子商户号：交易身份随批次漂移，无法按商户对平'
    },
    {
      label: '疑似平台号代用',
      value: String(suspects),
      unit: '条',
      tone: suspects > 0 ? ('down' as const) : ('neutral' as const),
      hint: '不能拿平台商户号代替子商户号，否则资金进平台账户'
    },
    {
      label: '缺渠道回执',
      value: String(noReceipt),
      unit: '条',
      tone: noReceipt > 0 ? ('warn' as const) : ('neutral' as const),
      hint: '平台「已提交」≠ 渠道「已开通」：无回执的映射不得用于下单'
    }
  ]
})

async function loadChannels(): Promise<void> {
  try {
    const list = await fetchChannels()
    channels.value = list.map((row) => row.channel_name)
  } catch {
    // 渠道下拉只是筛选项：取不到时退回"全部渠道"，不阻塞台账主体。
    channels.value = []
  }
}

function onSearch(): void {
  void search({})
}

function onReset(): void {
  filters.keyword = ''
  filters.channel_name = ''
  void search({})
}

onMounted(async () => {
  if (!canRead) return
  await Promise.all([loadChannels(), load()])
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <h1 class="page__title">进件与子商户号映射台账</h1>
      <p class="page__hint">
        <strong>一商户一号</strong>：同一平台商户号只能对应一个渠道子商户号；同一渠道下子商户号不得跨商户共用。
        <strong>不得用平台号或服务商号代替子商户号</strong>——下单前置校验「商户 ↔ 号源 ↔ 应用标识 ↔ 子商户号」
        四方一致，代替会被直接拒绝并告警。台账<strong>只读</strong>，变更只能走迁移 / 换绑或转签。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      title="没有查看映射台账的权限"
      description="当前账号缺少「进件读取」权限。映射台账含商户号与渠道子商户号，可用于拼装下单身份，仅平台进件岗、渠道运维与审计可查。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="台账概览" />

      <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>

      <div class="toolbar">
        <label class="field">
          <span>关键字（商户名 / 子商户号）</span>
          <input v-model="filters.keyword" placeholder="支持商户名与子商户号" @keyup.enter="onSearch" />
        </label>
        <label class="field">
          <span>渠道</span>
          <select v-model="filters.channel_name" @change="onSearch">
            <option value="">全部渠道</option>
            <option v-for="name in channels" :key="name" :value="name">{{ name }}</option>
          </select>
        </label>
        <div class="toolbar__actions">
          <button type="button" class="button is-ghost" @click="onReset">重置</button>
        </div>
      </div>

      <MappingTable
        :rows="rows"
        :total="total"
        :page="page"
        :page-size="pageSize"
        :state="status"
        :loading="status === 'loading'"
        :error-text="errorMessage"
        :multi="multi"
        :owner-counts="ownerCounts"
        @retry="load"
        @page-change="setPage"
      />

      <p class="foot-note">
        没有「新增映射」「修改子商户号」入口，这是设计而非缺失：映射由进件与渠道报备产生，
        原地改子商户号会让历史交易无法按写入时的映射快照还原。
      </p>

      <MappingAnomalyPanel :rows="rows" />

      <dl class="rules">
        <div v-for="rule in MAPPING_RULES" :key="rule.title">
          <dt>{{ rule.title }}</dt>
          <dd>{{ rule.body }}</dd>
        </div>
      </dl>
    </template>
  </section>
</template>

<style scoped>
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: end;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.toolbar__actions {
  display: flex;
  gap: var(--space-2);
}

.foot-note {
  margin: var(--space-3) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}

.rules {
  display: grid;
  gap: var(--space-3) var(--space-5);
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  padding: var(--space-4) var(--space-5);
  margin: var(--space-4) 0 0;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.rules dt {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label);
}

.rules dd {
  margin: var(--space-1) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}
/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */
@keyframes glass-rise {
  from {
    opacity: 0;
    transform: translateY(12px);
  }

  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.glass-page.page-enter {
  animation: glass-rise var(--dur-base, 420ms) var(--ease-out, cubic-bezier(0.22, 0.61, 0.36, 1))
    both;
}

.glass-page :deep(.pay-stat-strip),
.glass-page :deep(.pay-query-form),
.glass-page :deep(.pay-data-table),
.glass-page :deep(.pay-tabs),
.glass-page :deep(.pay-detail-panel),
.glass-page :deep(.pay-page-state),
.glass-page :deep(.form-grid),
.glass-page :deep(.block),
.glass-page :deep(.card) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

.glass-page .page__title,
.glass-page :deep(.pane__title),
.glass-page :deep(.block__title),
.glass-page :deep(.card__title) {
  background: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  background-clip: text;
  color: transparent;
  -webkit-background-clip: text;
}

.glass-page :deep(.pay-stat-strip__item.is-lead) {
  background: var(--brand-gradient-soft, var(--accent-soft));
}

.glass-page :deep(.pay-data-table__table th) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.1));
  backdrop-filter: blur(10px);
}

.glass-page :deep(.pay-data-table__table td) {
  background: transparent;
}

.glass-page :deep(.pay-data-table__table tbody tr:hover td) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
}

.glass-page :deep(.pay-query-form__submit),
.glass-page :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  border-color: transparent;
}

.glass-page :deep(.pay-query-form__submit:hover:not(:disabled)),
.glass-page
  :deep(.button:not(.is-ghost):not(.is-danger):not(.is-danger-solid):hover:not(:disabled)) {
  background-color: transparent;
  background-image: var(--brand-gradient, linear-gradient(120deg, var(--accent), var(--accent-2)));
  box-shadow: 0 8px 22px var(--accent-soft, rgba(58, 49, 184, 0.22));
  filter: brightness(1.06);
}

.glass-page :deep(.pay-stat-strip) {
  transition:
    transform var(--dur-base, 240ms) var(--ease-out, ease),
    box-shadow var(--dur-base, 240ms) var(--ease-out, ease);
}

.glass-page :deep(.pay-stat-strip:hover) {
  box-shadow: var(--glass-shadow, 0 24px 56px rgba(15, 23, 42, 0.18));
  transform: translateY(-2px);
}

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */
.glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
  animation: glass-rise var(--dur-base, 360ms) var(--ease-out, ease) both;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(1)) {
  animation-delay: 30ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(2)) {
  animation-delay: 60ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(3)) {
  animation-delay: 90ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(4)) {
  animation-delay: 120ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(5)) {
  animation-delay: 150ms;
}

.glass-page :deep(.pay-data-table__table tbody tr:nth-child(6)) {
  animation-delay: 180ms;
}

@media (width <= 720px) {
  .glass-page :deep(.pay-stat-strip) {
    grid-template-columns: 1fr;
  }

  .glass-page :deep(.pay-stat-strip__item + .pay-stat-strip__item)::before {
    display: none;
  }

  .glass-page :deep(.pay-query-form) {
    flex-direction: column;
    align-items: stretch;
  }
}

@media (prefers-reduced-motion: reduce) {
  .glass-page.page-enter,
  .glass-page :deep(.pay-data-table__table tbody tr:nth-child(-n + 6)) {
    animation: none;
  }

  .glass-page :deep(.pay-stat-strip) {
    transition: none;
  }
}
/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */
.glass-page :deep(.create),
.glass-page :deep(.form),
.glass-page :deep(.stepbar) {
  background: var(--glass-bg, rgba(255, 255, 255, 0.06));
  border: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  border-radius: var(--radius-lg, 18px);
  box-shadow: var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14));
  backdrop-filter: blur(18px) saturate(1.25);
}

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */
.glass-page :deep(.pay-drawer__panel) {
  background: var(--glass-bg-strong, rgba(255, 255, 255, 0.12));
  border-left: 1px solid var(--glass-border, rgba(255, 255, 255, 0.18));
  box-shadow: var(--glass-shadow, 0 24px 60px rgba(15, 23, 42, 0.2));
  backdrop-filter: blur(22px) saturate(1.2);
}

.glass-page :deep(.pay-drawer__scrim) {
  background: var(--scrim, rgba(5, 9, 20, 0.42));
  backdrop-filter: blur(4px);
}

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */
.glass-page :deep(.pay-query-form:focus-within) {
  border-color: var(--glass-border, rgba(255, 255, 255, 0.28));
  box-shadow:
    var(--glass-shadow, 0 18px 46px rgba(15, 23, 42, 0.14)),
    0 0 0 3px var(--accent-soft, rgba(58, 49, 184, 0.18));
}

@media (width <= 720px) {
  .glass-page .page__header {
    flex-direction: column;
  }

  .glass-page .page__actions,
  .glass-page .page__header-actions {
    align-items: flex-start;
    justify-content: flex-start;
    width: 100%;
  }
}

</style>
