<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { createIdempotencyKey, describeRequestError, formatDate } from '@pos-web/shared'
import { PayDataTable, PayPageState, PayStatusTag, type PayTableColumn } from '@pos-web/ui'
import {
  buildMigrationChecks,
  migrateSource,
  type SourceAdminView
} from '@/api/source-edit'
import type { SpView } from '@/api/sp'

/**
 * 号源迁移换绑（需求 §4.10.2 编辑行 + §4.8）。
 *
 * 迁移是**唯一**合法换归属路径：不允许原地改 `owner_tenant_id`。
 * 三个前置检查分开显示——运营需要知道"卡在哪一项"，合并成"不满足条件"等于让人猜。
 */
const props = defineProps<{
  sources: readonly SourceAdminView[]
  providers: readonly SpView[]
  readonly: boolean
  /** 从列表行“迁移”进入时预选的号源编号。 */
  initialSourceNo?: string
}>()

const emit = defineEmits<{ done: [message: string] }>()

const selectedNo = ref(props.initialSourceNo ?? '')
const targetSpNo = ref('')
const reason = ref('')
const errors = ref<readonly string[]>([])
const busy = ref(false)

watch(
  () => props.initialSourceNo,
  (value) => {
    if (value) selectedNo.value = value
  }
)

const columns: readonly PayTableColumn[] = [
  { key: 'source_no', title: '号源编号', dataIndex: 'source_no', width: 120 },
  { key: 'source_name', title: '名称', dataIndex: 'source_name', width: 180 },
  { key: 'channel_name', title: '渠道', dataIndex: 'channel_name', width: 110 },
  { key: 'sp_no', title: '归属服务商', dataIndex: 'sp_no', width: 130 },
  { key: 'access_mode', title: '通道商模式', dataIndex: 'access_mode', width: 110 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'unknown_count', title: '未知态', dataIndex: 'unknown_count', width: 90, align: 'right' },
  { key: 'cert_expire_date', title: '凭证到期', dataIndex: 'cert_expire_date', width: 120 }
]

const current = computed<SourceAdminView | null>(
  () => props.sources.find((row) => row.source_no === selectedNo.value) ?? null
)

const spOptions = computed<readonly string[]>(() => props.providers.map((row) => row.sp_no))

const checks = computed(() =>
  buildMigrationChecks({
    source: current.value,
    targetSpNo: targetSpNo.value,
    spOptions: spOptions.value
  })
)

const blocked = computed(() => checks.value.some((item) => !item.passed))

watch([selectedNo, targetSpNo], () => {
  errors.value = []
  reason.value = ''
})

function submit(): void {
  errors.value = []
  if (!current.value) {
    errors.value = ['请先在下方表格中选择要迁移的号源']
    return
  }
  if (blocked.value) {
    errors.value = ['迁移前置检查未全部通过，请先处理上方标红的项']
    return
  }
  if (reason.value.trim().length < 4) {
    errors.value = ['迁移原因至少 4 个字：迁移会改历史责任归属，必须留可审计的原因']
    return
  }
  void run()
}

async function run(): Promise<void> {
  busy.value = true
  try {
    const target = current.value
    if (!target) return
    const migrated = await migrateSource(
      {
        source_no: target.source_no,
        target_sp_no: targetSpNo.value,
        reason: reason.value.trim()
      },
      createIdempotencyKey()
    )
    emit(
      'done',
      `号源 ${migrated.source_no} 已迁移至 ${migrated.target_sp_no}。` +
        '迁移记入分配审计；迁移时点的在途与历史交易仍按原归属快照统计，不会被改写。'
    )
    selectedNo.value = ''
    targetSpNo.value = ''
    reason.value = ''
  } catch (caught) {
    errors.value = [describeError(caught)]
  } finally {
    busy.value = false
  }
}

/** 错误文案统一走 shared，避免与其它页面口径不一致。 */
const describeError = describeRequestError
</script>

<template>
  <div class="migrate">
    <PayDataTable
      :columns="columns"
      :rows="props.sources"
      row-key="source_no"
      :total="props.sources.length"
      :selected-key="selectedNo || null"
      empty-scene="firstUse"
      empty-text="还没有任何号源，因此没有可迁移的对象。号源需先在「新建号源」建档（状态为未生效）后才会出现在这里。"
      @retry="emit('done', '已刷新号源清单')"
    >
      <template #bodyCell="{ column, record, text }">
        <template v-if="column.key === 'status'">
          <PayStatusTag :code="String(record.status ?? '')" kind="source" />
        </template>
        <template v-else-if="column.key === 'cert_expire_date'">
          {{ formatDate(record['cert_expire_date'] as string) }}
        </template>
        <template v-else>{{ text }}</template>
      </template>

      <template #actions="{ record }">
        <button
          type="button"
          class="link-button"
          @click="selectedNo = String(record.source_no ?? '')"
        >
          选择迁移
        </button>
      </template>
    </PayDataTable>

    <PayPageState
      v-if="!selectedNo"
      state="empty"
      title="请先在上方表格中选择一个号源"
      description="迁移按号源维度进行：需要先确定移动的是哪一个号源，才能校验它的在途、状态与凭证，并给出可迁移的结论。"
    />

    <form v-else class="card" @submit.prevent="submit">
      <h2 class="card__title">迁移 {{ selectedNo }}</h2>

      <dl v-if="current" class="facts">
        <div>
          <dt>当前归属服务商</dt>
          <dd>{{ current.sp_no }}</dd>
        </div>
        <div>
          <dt>渠道 / 模式（不可改）</dt>
          <dd>{{ current.channel_name }} / {{ current.access_mode }}</dd>
        </div>
        <div>
          <dt>当前状态</dt>
          <dd>{{ current.status }}</dd>
        </div>
        <div>
          <dt>单笔 / 日限额</dt>
          <dd class="tabular">
            {{ current.single_limit_display }} / {{ current.daily_limit_display }} 元
          </dd>
        </div>
      </dl>

      <ul class="checks">
        <li v-for="item in checks" :key="item.key" :class="item.passed ? 'is-ok' : 'is-blocked'">
          <span class="checks__mark" aria-hidden="true">{{ item.passed ? '✓' : '✕' }}</span>
          <div>
            <strong>{{ item.label }}</strong>
            <p>{{ item.detail }}</p>
          </div>
        </li>
      </ul>

      <div v-if="errors.length > 0" class="alert" role="alert">
        <p v-for="item in errors" :key="item">{{ item }}</p>
      </div>

      <div class="grid">
        <label class="field">
          <span>目标服务商</span>
          <select v-model="targetSpNo" :disabled="props.readonly">
            <option value="">请选择目标服务商</option>
            <option v-for="row in props.providers" :key="row.sp_no" :value="row.sp_no">
              {{ row.sp_no }} · {{ row.sp_name }}
            </option>
          </select>
        </label>
        <label class="field">
          <span>迁移原因（必填，可审计）</span>
          <input v-model="reason" placeholder="如 服务商退出承接，转签至 B 公司" :disabled="props.readonly" />
        </label>
      </div>

      <footer class="actions">
        <button type="submit" class="button" :disabled="props.readonly || busy || blocked">
          {{ busy ? '迁移中…' : '确认迁移' }}
        </button>
      </footer>

      <p class="foot-note">
        迁移只改归属关系，不改号源编号、不改渠道与模式。迁移前后历史交易按写入时的归属快照统计，
        不会被重算——这是对账能复现的前提。
      </p>
    </form>
  </div>
</template>

<style scoped>
.migrate {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-4) var(--space-5);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.card__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.facts {
  display: grid;
  gap: var(--space-2) var(--space-5);
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  margin: 0;
}

.facts > div {
  display: grid;
  gap: var(--space-1);
  grid-template-columns: 140px minmax(0, 1fr);
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--border);
}

.facts dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.facts dd {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.checks {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: 0;
  margin: 0;
  list-style: none;
}

.checks li {
  display: grid;
  gap: var(--space-2);
  grid-template-columns: 20px minmax(0, 1fr);
  padding: var(--space-3);
  background: var(--panel-2);
  border-left: 3px solid var(--up);
  border-radius: var(--radius-sm);
}

.checks li.is-blocked {
  background: var(--down-soft);
  border-left-color: var(--down);
}

.checks__mark {
  color: var(--up);
  font-weight: 600;
  font-size: var(--text-body);
}

.checks li.is-blocked .checks__mark {
  color: var(--down);
}

.checks strong {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.checks p {
  margin: var(--space-1) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.alert {
  padding: var(--space-3);
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.alert p {
  margin: 0;
}

.alert p + p {
  margin-top: var(--space-1);
}

.grid {
  display: grid;
  gap: var(--space-3) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
}

.actions {
  display: flex;
  justify-content: flex-end;
}

.foot-note {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
