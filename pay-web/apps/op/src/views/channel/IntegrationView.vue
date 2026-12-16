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
  <section class="page page-enter">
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

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
