<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useList, usePagedList } from '@pos-web/access'
import { createIdempotencyKey, formatDateTime, displayValue } from '@pos-web/shared'
import {PayDataTable, PayStatusTag, type PayTableColumn   , PayModal, } from '@pos-web/ui'
import {
  fetchAnnouncements,
  fetchConfigs,
  offlineAnnouncement,
  publishAnnouncement,
  saveAnnouncement,
  type Announcement,
  type ConfigItem
} from '@/api/govern'
import { session } from '@/stores/instance'

/** P-OP-11 配置与公告：配置只读；公告可起草、发布、下线。 */
const auth = session().auth
const readonly = auth.readonly === true
const canConfig = auth.can('gov.config.read')
const canAnnRead = auth.can('gov.announcement.page')
const canAnnWrite = auth.can('gov.announcement.write') && !readonly

const configs = useList<ConfigItem>(() => fetchConfigs({}))
const announcements = usePagedList<Announcement>((query) =>
  fetchAnnouncements({ ...query, scope: filter.scope || undefined })
)
const filter = reactive({ scope: '' })
const actionError = ref('')
const saving = ref(false)
const showForm = ref(false)
const draft = reactive({
  ann_no: '',
  scope: 'ALL',
  tenant_id: '',
  title: '',
  content_ref: '',
  publish_at: '',
  expire_at: ''
})

const configColumns: readonly PayTableColumn[] = [
  { key: 'config_no', title: '配置号', dataIndex: 'config_no', width: 150 },
  { key: 'scope_type', title: '作用域', dataIndex: 'scope_type', width: 110 },
  { key: 'scope_ref', title: '作用对象', dataIndex: 'scope_ref', width: 130 },
  { key: 'config_key', title: '配置键', dataIndex: 'config_key', width: 220 },
  { key: 'config_value', title: '当前值', dataIndex: 'config_value', width: 200 },
  { key: 'version', title: '版本', dataIndex: 'version', width: 80, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 90 }
]

const annColumns: readonly PayTableColumn[] = [
  { key: 'ann_no', title: '公告号', dataIndex: 'ann_no', width: 150 },
  { key: 'title', title: '标题', dataIndex: 'title', width: 240 },
  { key: 'scope', title: '范围', dataIndex: 'scope', width: 100 },
  { key: 'tenant_id', title: '租户', dataIndex: 'tenant_id', width: 110 },
  { key: 'publish_at', title: '发布时间', dataIndex: 'publish_at', width: 160 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 140 }
]

const hotCount = computed(() => configs.rows.value.filter((row) => row.hot_reload === 1).length)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function run(action: () => Promise<void>): Promise<void> {
  actionError.value = ''
  saving.value = true
  try {
    await action()
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    saving.value = false
  }
}

function submitDraft(): void {
  if (!draft.ann_no || !draft.title) {
    actionError.value = '公告号与标题都必须填写'
    return
  }
  void run(async () => {
    await saveAnnouncement(
      {
        ann_no: draft.ann_no,
        scope: draft.scope,
        tenant_id: draft.tenant_id || undefined,
        title: draft.title,
        content_ref: draft.content_ref || undefined,
        publish_at: draft.publish_at || undefined,
        expire_at: draft.expire_at || undefined
      },
      createIdempotencyKey()
    )
    showForm.value = false
    await announcements.load()
  })
}

function publish(row: Record<string, unknown>): void {
  const annNo = String(row['ann_no'] ?? '')
  const when = window.prompt(`公告 ${annNo} 的发布时间（ISO，留空为立即）：`) ?? ''
  void run(async () => {
    await publishAnnouncement(annNo, when)
    await announcements.load()
  })
}

function offline(row: Record<string, unknown>): void {
  const annNo = String(row['ann_no'] ?? '')
  if (!window.confirm(`下线公告 ${annNo}？下线后各端立即不可见。`)) return
  void run(async () => {
    await offlineAnnouncement(annNo)
    await announcements.load()
  })
}

function searchAnn(): void {
  void announcements.search({ scope: filter.scope || undefined })
}

onMounted(() => {
  if (canConfig) void configs.load()
  if (canAnnRead) void announcements.load()
})
</script>

<template>
  <div class="panel">
    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <section v-if="canConfig" class="block">
      <header class="block__header">
        <h2 class="block__title">配置项</h2>
        <span class="block__meta">
          只读 · 共 {{ configs.rows.value.length }} 项，其中热加载 {{ hotCount }} 项
        </span>
      </header>
      <PayDataTable
        :columns="configColumns"
        :rows="configs.rows.value"
        row-key="config_no"
        :state="configs.status.value"
        :loading="configs.status.value === 'loading'"
        :error-text="configs.errorMessage.value"
        empty-text="没有配置项"
        readonly
        @retry="configs.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'config_value'" class="mono">{{
            record.config_value ?? '—'
          }}</span>
          <PayStatusTag
            v-else-if="column.key === 'status'"
            kind="notify"
            :code="String(record.status ?? '')"
          />
        <PayStatusTag
          v-else-if="column.key === 'status'"
          dict="enableStatus"
          :code="String(record['status'] ?? '')"
        />
        <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>
      </PayDataTable>
      <p class="block__note">
        配置写入口不在本页：openapi 只提供 GET
        /v1/admin/govern/configs，变更走发布单与审批流，避免绕过双人复核。
      </p>
    </section>

    <section v-if="canAnnRead" class="block">
      <header class="block__header">
        <h2 class="block__title">公告</h2>
        <div class="block__tools">
          <label class="field">
            <span>范围</span>
            <select v-model="filter.scope" @change="searchAnn">
              <option value="">全部</option>
              <option value="ALL">全部端</option>
              <option value="PARTNER">服务商</option>
              <option value="MCH">商户</option>
            </select>
          </label>
          <button v-if="canAnnWrite" type="button" class="button" @click="showForm = !showForm">
            {{ showForm ? '收起' : '新建公告' }}
          </button>
        </div>
      </header>

      <PayModal
        :open="showForm && canAnnWrite"
        title="新建公告"
        width="md"
        @close="showForm = false"
      >
        <div class="form-grid">
        <label class="field"
          ><span>公告号</span><input v-model="draft.ann_no" placeholder="ANN_ 开头"
        /></label>
        <label class="field"><span>标题</span><input v-model="draft.title" /></label>
        <label class="field">
          <span>范围</span>
          <select v-model="draft.scope">
            <option value="ALL">全部端</option>
            <option value="PARTNER">服务商</option>
            <option value="MCH">商户</option>
          </select>
        </label>
        <label class="field"
          ><span>租户</span><input v-model="draft.tenant_id" placeholder="可选"
        /></label>
        <label class="field"
          ><span>正文引用</span><input v-model="draft.content_ref" placeholder="文档或对象存储引用"
        /></label>
        <label class="field"
          ><span>发布时间</span><input v-model="draft.publish_at" placeholder="ISO，留空为草稿"
        /></label>
        <label class="field"
          ><span>失效时间</span><input v-model="draft.expire_at" placeholder="可选"
        /></label>
        <button type="button" class="button" :disabled="saving" @click="submitDraft">
          保存草稿
        </button>
      </div>

      </PayModal>

      <PayDataTable
        :columns="annColumns"
        :rows="announcements.rows.value"
        row-key="ann_no"
        :state="announcements.status.value"
        :loading="announcements.status.value === 'loading'"
        :error-text="announcements.errorMessage.value"
        empty-text="还没有公告"
        empty-art
        @retry="announcements.load"
      >
        <template #bodyCell="{ column, record }">
          <span v-if="column.key === 'publish_at'">
            {{ formatDateTime(record.publish_at as string | null) }}
          </span>
          <PayStatusTag
            v-else-if="column.key === 'status'"
            kind="notify"
            :code="String(record.status ?? '')"
          />
          <span v-else>{{ displayValue(record[column.key]) }}</span>
        </template>

        <template #actions="{ record }">
          <button
            v-if="canAnnWrite && record.status !== 'ONLINE'"
            type="button"
            class="link-button"
            :disabled="saving"
            @click="publish(record)"
          >
            发布
          </button>
          <button
            v-if="canAnnWrite && record.status === 'ONLINE'"
            type="button"
            class="link-button"
            :disabled="saving"
            @click="offline(record)"
          >
            下线
          </button>
        </template>
      </PayDataTable>
    </section>
  </div>
</template>

<style scoped>
.panel {
  display: flex;
  flex-direction: column;
  gap: 28px;
}

.block {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.block__header {
  display: flex;
  justify-content: space-between;
  align-items: end;
  gap: 16px;
  flex-wrap: wrap;
}

.block__title {
  margin: 0;
  font-size: 17px;
}

.block__meta {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.block__tools {
  display: flex;
  gap: 10px;
  align-items: end;
}

.block__note {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
}

.button {
  align-self: end;
  height: 32px;
  padding: 0 14px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: 12px;
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}
</style>
