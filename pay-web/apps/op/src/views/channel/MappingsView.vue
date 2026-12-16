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
  <section class="page page-enter">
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

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
