<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { describeRequestError } from '@pos-web/shared'
import { PayPageState, PayStatStrip, type PayStatItem } from '@pos-web/ui'
import {
  evaluateReadiness,
  fetchIntegrationItems,
  type IntegrationItem,
  type ParamChangeResult
} from '@/api/integration'
import { fetchAdminSources, type SourceView } from '@/api/source'
import { session } from '@/stores/instance'
import IntegrationParamCard from './integration/IntegrationParamCard.vue'
import IntegrationChecklist from './integration/IntegrationChecklist.vue'

/**
 * P-OP-22 接口配置与联调清单（需求 §4.13.7、§4.10.1）。
 *
 * 三条硬规则塑造了这一页：
 * 1. **配置只读 + 变更走审批**：没有"保存"按钮，只有「提交变更审批」，
 *    回包是 `PENDING_APPROVAL`——文案只写"已提交审批"，绝不写"保存成功"（08 §8.3）。
 * 2. **回调必须 HTTPS**：前端先拦一次，理由讲清"HTTP 回调会被中间人篡改"。
 * 3. **未过联调清单的号源不得上线**：只认 `PASSED`，`TESTING` / `PENDING` 都算未通过。
 *
 * 页面按"号源"组织：参数属于号源，联调项按渠道登记，所以先选号源再取其渠道的清单。
 */
const auth = session().auth
const canRead = auth.can('channel.param.read')
const canWrite = auth.can('channel.param.write') && auth.readonly !== true

const sources = ref<readonly SourceView[]>([])
const selected = ref('')
const items = ref<readonly IntegrationItem[]>([])
const itemsLoading = ref(false)
const errorMessage = ref('')
const notice = ref('')

const filters = reactive({ channel_code: '', status: '' })
const paramCard = ref<InstanceType<typeof IntegrationParamCard> | null>(null)

const currentSource = computed(() => sources.value.find((row) => row.source_no === selected.value))
const readiness = computed(() => evaluateReadiness(items.value))

const stats = computed<readonly PayStatItem[]>(() => [
  {
    label: '联调项',
    value: String(readiness.value.total),
    unit: '项',
    hint: '按渠道逐项登记；未登记即未验收'
  },
  {
    label: '已通过',
    value: String(readiness.value.passed),
    unit: '项',
    tone:
      readiness.value.total > 0 && readiness.value.passed === readiness.value.total
        ? ('up' as const)
        : ('neutral' as const),
    hint: '只认「已通过」，联调中与未开始都算未通过'
  },
  {
    label: '上线放行',
    value: readiness.value.ready ? '可放行' : '被拦截',
    tone: readiness.value.ready ? ('up' as const) : ('down' as const),
    hint: readiness.value.ready
      ? '联调清单已全部通过，仍需上线四要素齐备'
      : '拦截未清空前，页面不提供任何「上线」入口'
  },
  {
    label: '当前号源',
    value: selected.value || '未选择',
    hint: currentSource.value
      ? `${currentSource.value.channel_code} · ${currentSource.value.source_name}`
      : '先选号源才能看到接入参数'
  }
])

async function loadSources(): Promise<void> {
  try {
    const list = await fetchAdminSources({})
    sources.value = list
    if (!selected.value && list.length > 0) selected.value = list[0]?.source_no ?? ''
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  }
}

async function loadItems(): Promise<void> {
  itemsLoading.value = true
  try {
    items.value = await fetchIntegrationItems({
      channel_code: filters.channel_code || undefined,
      status: filters.status || undefined
    })
  } catch (caught) {
    items.value = []
    errorMessage.value = describeRequestError(caught)
  } finally {
    itemsLoading.value = false
  }
}

async function onSourceChange(): Promise<void> {
  notice.value = ''
  filters.channel_code = currentSource.value?.channel_code ?? ''
  await Promise.all([loadItems(), paramCard.value?.load()])
}

function onSubmitted(result: ParamChangeResult): void {
  // 回包是「待审批」不是新配置：不能写"保存成功"，也不能伪造已生效的新值。
  notice.value = `${result.source_no} 的接入参数变更已提交审批，当前状态「待审批」——配置不会立即生效，审批通过后还需沙箱连通性自检。${result.notice}`
}

function onReset(): void {
  filters.channel_code = ''
  filters.status = ''
  void loadItems()
}

onMounted(async () => {
  if (!canRead) return
  await loadSources()
  filters.channel_code = currentSource.value?.channel_code ?? ''
  await loadItems()
})
</script>

<template>
  <section class="page glass-page page-enter">
    <header class="page__header">
      <h1 class="page__title">接口配置与联调清单</h1>
      <p class="page__hint">
        接口配置<strong>只读</strong>，变更走<strong>审批</strong>（回包为「待审批」，不立即生效）；回调地址
        <strong>必须 HTTPS</strong>；<strong>未过联调清单的号源无法上线</strong>——只认「已通过」，
        渠道口头确认不能替代验收记录。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      title="没有查看接口配置的权限"
      description="当前账号缺少「接口配置读取」权限。接入参数含回调地址与证书到期信息，仅平台渠道运维与安全岗可查；如需变更，请提交工单由渠道运维代为发起审批。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="联调概览" />

      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>
      <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>

      <div class="toolbar">
        <label class="field">
          <span>号源</span>
          <select v-model="selected" @change="onSourceChange">
            <option v-if="sources.length === 0" value="">暂无号源</option>
            <option v-for="row in sources" :key="row.source_no" :value="row.source_no">
              {{ row.source_no }} · {{ row.source_name }}
            </option>
          </select>
        </label>
        <label class="field">
          <span>联调渠道</span>
          <select v-model="filters.channel_code" @change="loadItems">
            <option value="">全部渠道</option>
            <option value="WXPAY">微信支付</option>
            <option value="ALIPAY">支付宝</option>
            <option value="UNIONPAY">银联·银行</option>
            <option value="DCEP">数字人民币</option>
          </select>
        </label>
        <label class="field">
          <span>联调结论</span>
          <select v-model="filters.status" @change="loadItems">
            <option value="">全部结论</option>
            <option value="PASSED">已通过</option>
            <option value="TESTING">联调中</option>
            <option value="PENDING">未开始</option>
          </select>
        </label>
        <div class="toolbar__actions">
          <button type="button" class="button is-ghost" @click="onReset">重置</button>
        </div>
      </div>

      <IntegrationParamCard
        ref="paramCard"
        :source-no="selected"
        :can-write="canWrite"
        @submitted="onSubmitted"
      />

      <IntegrationChecklist :items="items" :loading="itemsLoading" />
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
  align-items: center;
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
