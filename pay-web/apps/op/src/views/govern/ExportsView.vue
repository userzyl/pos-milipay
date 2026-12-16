<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayModal, PayPageState, PayStatStrip, type PayStatItem } from '@pos-web/ui'
import {
  EXPORT_IDEMPOTENT_MINUTES,
  EXPORT_SYNC_ROW_LIMIT,
  EXPORT_TASK_LIST_AVAILABLE,
  EXPORT_TYPES,
  EXPORT_VALID_DAYS,
  downloadExportTask,
  fetchExportTasks,
  normalizeExportStatus,
  saveBlob,
  submitExportTask,
  type ExportTaskRow
} from '@/api/export-center'
import { session } from '@/stores/instance'
import ExportContractBar from './exports/ExportContractBar.vue'
import ExportDetailPanel from './exports/ExportDetailPanel.vue'
import ExportSubmitForm from './exports/ExportSubmitForm.vue'
import ExportTaskTable from './exports/ExportTaskTable.vue'

/**
 * P-OP-24 统一导出中心（需求 §3.12.3）。
 *
 * 六条硬规则必须在页面上看得见，不能只活在代码里：
 * ① ≤ 5000 行同步下载、超过转异步；② 文件 7 天有效；③ 每个文件带哈希；
 * ④ 下载次数逐次累计；⑤ 首行与页脚写水印（导出人 + 时间 + 任务号）；
 * ⑥ 同一筛选 + 同一操作人 5 分钟内重复提交收敛到同一任务。
 *
 * 端点严格按后端 ExportAdminController 的 10 个域接口 + 详情 + 下载；
 * 后端没有任务列表端点，因此列表空态显式归因到"接口未就绪"，不伪造数据。
 * 状态由后端直出（PENDING / RUNNING / DONE / FAILED），不再做 SUCCESS→DONE 补丁。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('export.task.read')
const canCreate = auth.can('export.task.create') && !readonly
const canDownload = auth.can('export.task.download')

const rows = ref<readonly ExportTaskRow[]>([])
const total = ref(0)
const loading = ref(false)
const errorMessage = ref('')
const formError = ref('')
const showForm = ref(false)
const notice = ref('')
const busy = ref(false)
const detail = ref<ExportTaskRow | null>(null)

const filters = reactive({ status: '', export_type: '' })

const stats = computed<readonly PayStatItem[]>(() => {
  const done = rows.value.filter((row) => normalizeExportStatus(row.status) === 'DONE').length
  const running = rows.value.filter((row) => {
    const code = normalizeExportStatus(row.status)
    return code === 'PENDING' || code === 'RUNNING'
  }).length
  const expired = rows.value.filter((row) => normalizeExportStatus(row.status) === 'EXPIRED').length
  const downloads = rows.value.reduce((sum, row) => sum + row.download_count, 0)
  return [
    {
      label: '导出任务',
      value: String(total.value),
      unit: '个',
      hint: EXPORT_TASK_LIST_AVAILABLE
        ? `同期窗口 ${EXPORT_IDEMPOTENT_MINUTES} 分钟内的重复提交不新增任务`
        : '后端未提供任务列表端点，此项仅统计当前页已返回的任务'
    },
    {
      label: '可下载',
      value: String(done),
      unit: '个',
      tone: done > 0 ? ('up' as const) : ('neutral' as const),
      hint: `链接 ${EXPORT_VALID_DAYS} 天内有效，过期需重新导出（哈希会变）`
    },
    {
      label: '生成中',
      value: String(running),
      unit: '个',
      tone: running > 0 ? ('warn' as const) : ('neutral' as const),
      hint: `超过 ${EXPORT_SYNC_ROW_LIMIT} 行转异步生成，不必停在页面等`
    },
    {
      label: '累计下载',
      value: String(downloads),
      unit: '次',
      tone: expired > 0 ? ('warn' as const) : ('neutral' as const),
      hint: `当前页累计；其中 ${expired} 个任务已过期`
    }
  ]
})

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await fetchExportTasks({
      status: filters.status || undefined,
      export_type: filters.export_type || undefined,
      page: 1,
      page_size: 50
    })
    rows.value = result.list
    total.value = result.total
  } catch (caught) {
    rows.value = []
    total.value = 0
    errorMessage.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

async function submit(payload: {
  export_type: string
  filters: Readonly<Record<string, string | undefined>>
  purpose: string
}): Promise<void> {
  if (!canCreate) return
  formError.value = ''
  notice.value = ''
  if (!EXPORT_TYPES.some((meta) => meta.code === payload.export_type)) {
    formError.value = '导出类型必须取自白名单：导出不是越权后门'
    return
  }
  if (payload.purpose.length < 4) {
    formError.value = '用途至少 4 个字；当前后端 DTO 未接收用途字段，短期仅作本地备注（缺口已登记）'
    return
  }
  busy.value = true
  try {
    // 幂等键在点击这一刻生成；后端按筛选 JSON + 操作人 + 5 分钟时间片自行收敛。
    const result = await submitExportTask(
      {
        export_type: payload.export_type,
        filters: payload.filters,
        purpose: payload.purpose
      },
      createIdempotencyKey()
    )
    const code = normalizeExportStatus(result.status)
    const label = code === 'DONE' ? '可下载' : code === 'FAILED' ? '生成失败' : '排队中'
    notice.value =
      `已提交导出任务 ${result.export_no}（当前「${label}」）。` +
      (code === 'DONE'
        ? `行数未超过服务端 ${EXPORT_SYNC_ROW_LIMIT} 行阈值，文件已生成。`
        : '任务异步生成，完成后可按任务号下载。') +
      `文件 ${EXPORT_VALID_DAYS} 天内有效；同一筛选 + 同一操作人 ${EXPORT_IDEMPOTENT_MINUTES} 分钟内再次提交会收敛到这个任务号。` +
      (EXPORT_TASK_LIST_AVAILABLE
        ? ''
        : ' 后端暂无任务列表端点，下方列表不会显示该任务；请按任务号查看详情与下载。')
    await load()
    showForm.value = false
  } catch (caught) {
    formError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

async function download(row: ExportTaskRow): Promise<void> {
  if (!canDownload) return
  busy.value = true
  notice.value = ''
  try {
    const blob = await downloadExportTask(row.export_no)
    saveBlob(blob, `${row.export_no}.csv`)
    notice.value = `${row.export_no} 已开始下载。每次下载都会累加下载次数并记入导出审计；文件 ${EXPORT_VALID_DAYS} 天后失效。`
    await load()
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

function onReset(): void {
  filters.status = ''
  filters.export_type = ''
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">统一导出中心</h1>
      <p class="page__hint">
        不超过 <strong>{{ EXPORT_SYNC_ROW_LIMIT }} 行走同步下载</strong>，超过转异步任务；文件
        <strong>{{ EXPORT_VALID_DAYS }} 天有效</strong>；每个文件带<strong>哈希</strong>、<strong>下载次数</strong>与<strong>水印</strong>；
        同一筛选 + 同一操作人
        <strong>{{ EXPORT_IDEMPOTENT_MINUTES }} 分钟内重复提交收敛到同一任务</strong>。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      title="没有查看导出任务的权限"
      description="当前账号缺少「导出任务读取」权限。导出会让数据离开平台，仅平台运营与审计岗可查；如需数据，请提交导出申请由运营代为生成。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="导出概览" />
      <ExportContractBar />

      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>
      <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
      <p v-if="!EXPORT_TASK_LIST_AVAILABLE" class="page__warn" role="status">
        后端未提供导出任务列表端点（GET /v1/admin/export/tasks 不存在），因此下方列表为空<strong>不代表没有任务</strong>。
        提交成功后请按返回的任务号查看详情与下载；本页不会伪造列表数据。
      </p>

      <div class="toolbar">
        <label class="field">
          <span>状态</span>
          <select v-model="filters.status" @change="load">
            <option value="">全部状态</option>
            <option value="PENDING">排队中</option>
            <option value="RUNNING">生成中</option>
            <option value="DONE">可下载</option>
            <option value="FAILED">生成失败</option>
            <option value="EXPIRED">已过期</option>
          </select>
        </label>
        <label class="field">
          <span>导出类型</span>
          <select v-model="filters.export_type" @change="load">
            <option value="">全部类型</option>
            <option v-for="meta in EXPORT_TYPES" :key="meta.code" :value="meta.code">
              {{ meta.label }}
            </option>
          </select>
        </label>
        <div class="toolbar__actions">
          <button type="button" class="button is-ghost" @click="onReset">重置</button>
          <button v-if="canCreate" type="button" class="button" @click="showForm = true">新建导出</button>
        </div>
      </div>

      <PayModal
        :open="showForm && canCreate"
        title="新建导出任务"
        subtitle="按真实后端契约选择导出域与筛选项；提交后生成可下载任务并留痕"
        width="lg"
        @close="showForm = false"
      >
        <ExportSubmitForm :busy="busy" :errors="formError" @submit="submit" />
      </PayModal>

      <ExportDetailPanel v-if="detail" :row="detail" @close="detail = null" />

      <ExportTaskTable
        :rows="rows"
        :total="total"
        :loading="loading"
        :error-text="errorMessage"
        :readonly="readonly"
        :can-download="canDownload"
        :busy="busy"
        :list-api-ready="EXPORT_TASK_LIST_AVAILABLE"
        @retry="load"
        @detail="detail = $event"
        @download="download"
      />

      <p class="foot-note">
        水印格式固定为「导出人 · 导出时间 · 任务号」，写在首行与页脚：文件被转发出去后仍能追到是谁导的。
        过期任务不再提供下载入口，这是设计而非缺失——链接有效期就是数据最小外泄窗口。
      </p>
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

.page__warn {
  padding: var(--space-2) var(--space-3);
  margin: 0 0 var(--space-4);
  color: var(--warn);
  font-size: var(--text-body);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}
</style>
