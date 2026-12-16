<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayModal, PayPageState, PayStatStrip } from '@pos-web/ui'
import {
  JOB_STATUS_LABEL,
  checkCron,
  copyJobDefinition,
  createJobDefinition,
  disableJobDefinition,
  disableNote,
  editJobDefinition,
  enableJobDefinition,
  executeJobDefinition,
  fetchJobDefinitionList,
  type JobCreatePayload,
  type JobDefinitionRow,
  type JobEditPayload
} from '@/api/job-definition'
import { session } from '@/stores/instance'
import JobCreateForm from './job-definitions/JobCreateForm.vue'
import JobRules from './job-definitions/JobRules.vue'
import JobEditForm from './job-definitions/JobEditForm.vue'
import JobTable from './job-definitions/JobTable.vue'
import { jobStats } from './job-definitions/job-stats'

/**
 * P-OP-28 任务定义管理（需求 §15.4.1–15.4.4，AUD-15）。
 *
 * 后端契约：列表 GET /definitions；新建/编辑走 /definition/create 与 /definition/edit；
 * 启停是 /definition/disable 与 /definition/enable 两个端点（job_code 走 query，无 status）；
 * 复制是 /definition/copy（query source_job_code + new_job_code）。
 *
 * 纪律通过真实字段表达：6 位 cron_expr；dimension 创建后不可改（EditCommand 不接受）；
 * exclusive_duty 由服务端核验唯一职责；financial 的双人与审批单号 op_no。
 */
const auth = session().auth
const readonly = auth.readonly === true
const submitterId = computed(() => auth.identity?.accountId ?? '')
const canPage = auth.can('job.definition.read')
const canCreate = auth.can('job.definition.create') && !readonly
const canEdit = auth.can('job.definition.edit') && !readonly
const canDisable = auth.can('job.definition.disable') && !readonly
const canEnable = auth.can('job.definition.enable') && !readonly
const canCopy = auth.can('job.definition.copy') && !readonly
const canExecute = auth.can('gov.job.execute') && !readonly

const filters = reactive({ keyword: '', status: '' })
const rows = ref<readonly JobDefinitionRow[]>([])
const loading = ref(false)
const errorMessage = ref('')
const notice = ref('')
const editErrors = ref<readonly string[]>([])
const busy = ref(false)
const showCreate = ref(false)

/**
 * 后端 `definitions()` 没有筛选参数：无论真实后端还是 fixtures，都在这里做一次本地过滤。
 * `fetchJobDefinitionList` 仍透传筛选串，仅为 fixtures 过滤保持一致。
 */
const visibleRows = computed(() => {
  const keyword = filters.keyword.trim().toLowerCase()
  return rows.value.filter((row) => {
    const matchKeyword =
      !keyword || `${row.job_code} ${row.job_name}`.toLowerCase().includes(keyword)
    const matchStatus = !filters.status || row.status === filters.status
    return matchKeyword && matchStatus
  })
})
const stats = computed(() => jobStats(visibleRows.value))

// 只保留"当前编辑哪条任务"这一件事；表单值在 JobEditForm 内，key 绑定 job_code 保证切换行时重置。
const editing = ref<JobDefinitionRow | null>(null)

async function load(): Promise<void> {
  loading.value = true
  errorMessage.value = ''
  try {
    rows.value = await fetchJobDefinitionList({
      keyword: filters.keyword || undefined,
      status: filters.status || undefined
    })
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

async function submitCreate(payload: JobCreatePayload): Promise<void> {
  busy.value = true
  notice.value = ''
  try {
    const created = await createJobDefinition(payload, createIdempotencyKey())
    notice.value = payload.financial
      ? `任务 ${created.job_code} 已创建；资金类由后端默认设为「已停用」，须双人确认后走独立的启用动作。`
      : `任务 ${created.job_code} 已创建；非资金类由后端直接登记为「${
          JOB_STATUS_LABEL[created.status] ?? created.status
        }」。请确认配置无误。`
    showCreate.value = false
    await load()
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

function startEdit(row: JobDefinitionRow): void {
  editing.value = row
  editErrors.value = []
}

async function submitEdit(payload: JobEditPayload): Promise<void> {
  editErrors.value = []
  if (!editing.value) {
    editErrors.value = ['请先在表格行上点「改配置」以选择任务']
    return
  }
  const check = checkCron(payload.cron_expr)
  if (!check.ok) {
    editErrors.value = [check.reason]
    return
  }
  if (!Number.isSafeInteger(payload.timeout_seconds) || payload.timeout_seconds < 1) {
    editErrors.value = ['超时秒数必须是正整数（后端字段 timeout_seconds）']
    return
  }
  if (!Number.isSafeInteger(payload.retry_times) || payload.retry_times < 0) {
    editErrors.value = ['重试次数必须是非负整数']
    return
  }
  if (!Number.isSafeInteger(payload.retry_backoff_seconds) || payload.retry_backoff_seconds < 0) {
    editErrors.value = ['重试退避秒数必须是非负整数']
    return
  }
  if (editing.value.financial) {
    if (payload.op_no.trim().length < 4) {
      editErrors.value = ['资金类任务改 cron 必须提供审批单号 op_no（至少 4 个字符）']
      return
    }
    if (!payload.confirmer.trim()) {
      editErrors.value = ['资金类任务改 cron 必须提供确认人账号（提交人 ≠ 确认人）']
      return
    }
    if (submitterId.value && payload.confirmer.trim() === submitterId.value) {
      editErrors.value = ['资金类任务不能由提交人自己确认，请换一个确认人账号']
      return
    }
  }
  busy.value = true
  try {
    await editJobDefinition(payload, createIdempotencyKey())
    notice.value = `任务 ${payload.job_code} 的编辑已提交；分片维度不在 EditCommand 白名单内，变更需发版。`
    editing.value = null
    await load()
  } catch (caught) {
    editErrors.value = [describeRequestError(caught)]
  } finally {
    busy.value = false
  }
}

async function toggle(row: JobDefinitionRow): Promise<void> {
  const disabling = row.status === 'ENABLED'
  if (disabling) {
    if (!window.confirm(`确认停用 ${row.job_code}？${disableNote(row)}`)) return
  }

  let confirmer = ''
  let reason = ''
  if (disabling) {
    reason = (window.prompt('停用原因（写入 remark，可留空）：') ?? '').trim()
  } else if (row.financial) {
    confirmer = (
      window.prompt('资金类启用必须双人，请输入确认人账号（不得与提交人相同）：') ?? ''
    ).trim()
    if (!confirmer) {
      errorMessage.value = '资金类任务启用必须提供确认人账号，已取消。'
      return
    }
    if (submitterId.value && confirmer === submitterId.value) {
      errorMessage.value = '资金类任务不能由提交人自己确认，已取消。'
      return
    }
  }

  busy.value = true
  notice.value = ''
  errorMessage.value = ''
  try {
    // 同一 job_code 的两种状态迁移走两个不同端点，query 里没有 status 字段。
    const result = disabling
      ? await disableJobDefinition(row.job_code, createIdempotencyKey(), { reason })
      : await enableJobDefinition(row.job_code, createIdempotencyKey(), { confirmer })
    notice.value = `任务 ${result.job_code} 已${disabling ? '停用' : '启用'}（当前「${
      JOB_STATUS_LABEL[result.status] ?? result.status
    }」）。`
    await load()
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

/**
 * 触发一次执行（§15.4.3）。危险动作：二次确认；资金类额外提示双人/审批要求由服务端核验。
 * 后端无执行记录列表 GET，所以执行后只回显本次 JobRecord 的关键字段，不建看板。
 */
async function execute(row: JobDefinitionRow): Promise<void> {
  if (!window.confirm(`确认立即执行任务 ${row.job_code}？执行会写入记录并触发真实作业。`)) return
  busy.value = true
  notice.value = ''
  errorMessage.value = ''
  try {
    const record = await executeJobDefinition(
      { job_code: row.job_code, shard_no: null },
      createIdempotencyKey()
    )
    notice.value = `任务 ${record.job_code} 已触发执行：作业号 ${record.job_no}，状态 ${
      record.status
    }。执行记录看板需后端补查询端点后开放。`
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

async function copy(row: JobDefinitionRow): Promise<void> {
  const input = window.prompt(`以 ${row.job_code} 为模板新建，请输入新任务编码：`) ?? ''
  const newCode = input.trim().toUpperCase()
  if (!newCode) return
  if (!/^[A-Z0-9-]{3,24}$/.test(newCode)) {
    errorMessage.value = '新任务编码必须是 3-24 位大写字母、数字或连字符'
    return
  }
  busy.value = true
  notice.value = ''
  errorMessage.value = ''
  try {
    const created = await copyJobDefinition(row.job_code, newCode, createIdempotencyKey())
    notice.value = `已由 ${row.job_code} 复制为 ${created.job_code}；后端默认「已停用」，须人工确认后启用。`
    await load()
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

function onReset(): void {
  filters.keyword = ''
  filters.status = ''
  void load()
}

// 页面挂载即加载任务定义；原实现漏了这一处，导致列表永远显示 0 条（仅筛选/重置后才请求）。
onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">任务定义管理</h1>
        <p class="page__hint">
          cron 必须 <strong>6 位</strong>（秒 分 时 日 月 周）；<strong>分片维度创建后不可改</strong>（后端无分片数字段，变更需发版）；
          <strong>唯一职责任务停用</strong>由服务端核验，资金类<strong>启停与改 cron 需双人</strong>。
        </p>
      </div>
    </header>

    <PayPageState
      v-if="!canPage"
      state="forbidden"
      title="没有查看任务定义的权限"
      description="当前账号缺少「任务定义读取」权限。任务编码会写进执行记录、告警与值班手册，仅平台运维与审计可查；如需调整，请联系平台运维。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="任务定义概览" />

      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>
      <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>

      <div class="toolbar">
        <label class="field">
          <span>关键字（名称 / 编码）</span>
          <input v-model="filters.keyword" @keyup.enter="load" />
        </label>
        <label class="field">
          <span>状态</span>
          <select v-model="filters.status" @change="load">
            <option value="">全部状态</option>
            <option value="ENABLED">已启用</option>
            <option value="DISABLED">已停用</option>
          </select>
        </label>
        <div class="toolbar__actions">
          <button type="button" class="button is-ghost" @click="onReset">重置</button>
          <button v-if="canCreate" type="button" class="button" @click="showCreate = !showCreate">
            {{ showCreate ? '收起' : '新建任务定义' }}
          </button>
        </div>
      </div>

      <PayModal
        :open="showCreate && canCreate"
        title="新建任务定义"
        width="lg"
        @close="showCreate = false"
      >
        <JobCreateForm
          :submitter-id="submitterId"
          @submit="submitCreate"
          @cancel="showCreate = false"
        />
      </PayModal>

      <PayModal
        :open="editing !== null"
        :title="editing ? `编辑任务定义 · ${editing.job_code}` : '编辑任务定义'"
        width="lg"
        @close="editing = null"
      >
          <JobEditForm
          v-if="editing"
          :key="editing.job_code"
          :job-code="editing.job_code"
          :cron-expr="editing.cron_expr"
          :timeout-seconds="editing.timeout_seconds"
          :retry-times="editing.retry_times"
          :retry-backoff-seconds="editing.retry_backoff_seconds"
          :alarm-group="editing.alarm_group ?? ''"
          :owner="editing.owner ?? ''"
          :financial="editing.financial"
          :submitter-id="submitterId"
          :busy="busy"
          :errors="editErrors"
          @submit="submitEdit"
          @cancel="editing = null"
          />
      </PayModal>

      <JobTable
        :rows="visibleRows"
        :loading="loading"
        :error-text="errorMessage"
        :busy="busy"
        :can-disable="canDisable"
        :can-enable="canEnable"
        :can-copy="canCopy"
        :can-edit="canEdit"
        :can-execute="canExecute"
        @retry="load"
        @execute="execute"
        @toggle="toggle"
        @copy="copy"
        @edit="startEdit"
      />

      <JobRules />
    </template>
  </section>
</template>

<style scoped>
/* 页头与卡片骨架已在 global.css / 子组件内定义，此处只保留本页独有的列表装饰。 */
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
</style>
