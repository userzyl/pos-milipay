<script setup lang="ts">
import { computed } from 'vue'
import { DictText, PayDataTable, PayQueryForm, type PayTableColumn } from '@pos-web/ui'
import { useListFilter } from '@/composables/useListFilter'
import {
  GO_LIVE_FACTORS,
  INTEGRATION_STATUS_LABEL,
  evaluateReadiness,
  type IntegrationItem
} from '@/api/integration'

/**
 * 联调清单与上线放行（需求 §4.13.7）。
 *
 * 规则只有一条，但它必须硬：**未过联调清单的号源不得上线**。
 * 只认 `PASSED`——`TESTING` 与 `PENDING` 都算未通过，
 * "渠道说可以了"不能替代联调清单（需求禁止项原话）。
 *
 * 判定由 `evaluateReadiness` 这个纯函数给出，页面只负责把"放行 / 拦截"
 * 与拦截清单原样呈现；最终判定仍在服务端，前端只是提前拦一次。
 *
 * 结论列**不套 `PayStatusTag`**：`applyment` 字典里 `PENDING` 是「待审核」、
 * `TESTING` 干脆没有条目，直接复用会显示成错误的语义（联调项不是审核单）。
 * 这里用 `INTEGRATION_STATUS_LABEL` 这一份权威映射，避免两套文案打架。
 */
const props = defineProps<{ items: readonly IntegrationItem[]; loading: boolean }>()

const TONE: Readonly<Record<string, string>> = {
  PASSED: 'is-passed',
  TESTING: 'is-testing',
  PENDING: 'is-pending'
}

const columns: readonly PayTableColumn[] = [
  { key: 'item_no', title: '编号', dataIndex: 'item_no', width: 90 },
  { key: 'item', title: '联调项', dataIndex: 'item', width: 230 },
  { key: 'channel_code', title: '渠道', dataIndex: 'channel_code', width: 110 },
  { key: 'env', title: '环境', dataIndex: 'env', width: 100 },
  { key: 'status', title: '结论', dataIndex: 'status', width: 110 },
  { key: 'owner', title: '责任方', dataIndex: 'owner', width: 120 }
]

/**
 * 列表筛选（关键字）。
 *
 * 筛选在**子组件内**做：`items` 是父页传进来的，父页自己还管着别的取数，
 * 在子组件放大 filter 比把状态提到父页更内聚（这个组件的职责就是"展示清单"）。
 */
const { state: filters, visible: visibleRows, filteredOut, clear: clearFilters } = useListFilter(
  computed(() => props.items),
  {
    searchable: (row) => [row.item_no, row.item, row.channel_code, row.owner],
    statusOf: (row) => row.status,
    statusOptions: ['PASSED', 'TESTING', 'PENDING']
  }
)

const readiness = computed(() => evaluateReadiness(props.items))

const gateTone = computed(() => (readiness.value.ready ? 'is-ok' : 'is-blocked'))

const gateText = computed(() =>
  readiness.value.ready
    ? '联调清单全部通过，该号源可进入上线流程'
    : `联调清单未全部通过（${readiness.value.passed}/${readiness.value.total}），该号源不得上线`
)

function statusLabel(code: string): string {
  return INTEGRATION_STATUS_LABEL[code] ?? code
}

function statusTone(code: string): string {
  return TONE[code] ?? 'is-pending'
}
</script>

<template>
  <section class="gate" aria-label="联调清单与上线放行">
    <header class="gate__head">
      <div>
        <h2 class="gate__title">联调清单与上线放行</h2>
        <p class="gate__hint">
          未过联调清单的号源<strong>无法上线</strong>：只认「已通过」，联调中与未开始都算未通过——
          渠道口头确认不能代替逐项验收记录。上线还需四要素齐备。
        </p>
      </div>
      <span class="gate__badge" :class="gateTone">{{ gateText }}</span>
    </header>

    <div v-if="!readiness.ready" class="gate__blockers">
      <strong>当前拦截项（{{ readiness.blockers.length }}）</strong>
      <ul>
        <li v-for="blocker in readiness.blockers" :key="blocker">{{ blocker }}</li>
      </ul>
      <p class="gate__blockers-foot">
        逐项通过后即可放行；拦截未清空前，页面不提供任何"上线"入口——这是设计而非缺失。
      </p>
    </div>

    <dl class="gate__factors">
      <div v-for="factor in GO_LIVE_FACTORS" :key="factor">
        <dt>上线要素</dt>
        <dd>{{ factor }}</dd>
      </div>
    </dl>

    <PayQueryForm @search="() => {}" @reset="clearFilters">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="编号 / 联调项 / 渠道 / 责任方"
          aria-label="按编号、联调项、渠道或责任方搜索"
        />
      </label>
      <label class="field">
        <span>结论</span>
        <select v-model="filters.status" aria-label="按结论筛选">
          <option value="">全部结论</option>
          <option v-for="item in ['PASSED', 'TESTING', 'PENDING']" :key="item" :value="item">
            {{ statusLabel(item) }}
          </option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="filteredOut" class="gate__empty">当前没有匹配的联调项。可以清空关键字或放宽结论条件。</p>

    <PayDataTable
      :searchable="false"
      :columns="columns"
      :rows="visibleRows"
      row-key="item_no"
      :total="items.length"
      :loading="loading"
      empty-scene="filtered"
      empty-text="当前渠道 / 结论条件下没有联调项。联调项按渠道逐条登记：切换渠道或把结论放宽到「全部」即可看到该渠道已登记的全部条目。"
    >
      <template #bodyCell="{ column, record, text }">
        <template v-if="column.key === 'status'">
          <span class="gate__status" :class="statusTone(String(record.status ?? ''))">
            {{ statusLabel(String(record.status ?? '')) }}
          </span>
        </template>
        <template v-else-if="column.key === 'env'">
          <DictText kind="envCode" :code="record.env as string | null | undefined" />
        </template>
        <template v-else-if="column.key === 'item_no' || column.key === 'channel_code'">
          <span class="cell-raw">{{ text }}</span>
        </template>
        <template v-else>{{ text }}</template>
      </template>
    </PayDataTable>
  </section>
</template>

<style scoped>
.gate {
  padding: var(--space-4) var(--space-5);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.gate__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: start;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.gate__title {
  margin: 0 0 var(--space-1);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.gate__hint {
  max-width: 760px;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.gate__hint strong {
  color: var(--ink-2);
  font-weight: 600;
}

.gate__badge {
  padding: var(--space-1) var(--space-3);
  font-weight: 600;
  font-size: var(--text-label);
  border-radius: var(--radius-pill);
  white-space: nowrap;
}

.gate__badge.is-ok {
  color: var(--up);
  background: var(--up-soft);
}

.gate__badge.is-blocked {
  color: var(--down);
  background: var(--down-soft);
}

.gate__blockers {
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--down-soft);
  border-left: 3px solid var(--down);
  border-radius: var(--radius-sm);
}

.gate__blockers strong {
  color: var(--down);
  font-weight: 600;
  font-size: var(--text-label);
}

.gate__blockers ul {
  padding-left: var(--space-4);
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.8;
}

.gate__blockers-foot {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}

.gate__factors {
  display: grid;
  gap: var(--space-2) var(--space-4);
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  margin: 0 0 var(--space-3);
}

.gate__factors dt {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.gate__factors dd {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.6;
}

.gate__status {
  display: inline-block;
  padding: 0 var(--space-2);
  font-weight: 500;
  font-size: var(--text-label);
  line-height: 22px;
  white-space: nowrap;
  border-radius: var(--radius-pill);
}

.gate__status.is-passed {
  color: var(--up);
  background: var(--up-soft);
}

.gate__status.is-testing {
  color: var(--info);
  background: var(--info-soft);
}

.gate__status.is-pending {
  color: var(--ink-3);
  background: var(--panel-2);
}
</style>
