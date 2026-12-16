<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { createIdempotencyKey, describeRequestError, formatDate, statusLabel } from '@pos-web/shared'
import { PayPageState, PayStatusTag } from '@pos-web/ui'
import { updateChannel, type ChannelAdminView } from '@/api/channel-edit'
import { changeChannelStatus } from '@/api/channel'

/**
 * 渠道编辑表单（需求 §4.10.1「编辑渠道」整行）。
 *
 * 允许改：名称、备注、维护窗口、默认成本版本（生成新版本）、能力矩阵、状态码映射、接口配置版本。
 * **不允许改**：渠道编码、渠道类型、SPI 适配器实现。
 *
 * 这里刻意**不给不可改字段渲染 disabled 输入框**：
 * 禁用态输入框会被读成"我现在权限不够"，而事实是"业务上永远不允许"。
 * 改为只读文本 + 常驻原因，并给出唯一合法出路（新建渠道并迁移号源）。
 */
const props = defineProps<{
  channels: readonly ChannelAdminView[]
  readonly: boolean
  canRead: boolean
  /** 从列表行“编辑”进入时预选的渠道编码。 */
  initialCode?: string
  /** 是否允许在本页变更渠道状态（上下线/维护）。 */
  canStatus?: boolean
}>()

const emit = defineEmits<{ done: [message: string] }>()

const selectedCode = ref(props.initialCode ?? '')
const errors = ref<readonly string[]>([])
const busy = ref(false)
const statusTarget = ref('')
const statusBusy = ref(false)
const STATUS_OPTIONS = ['ONLINE', 'OFFLINE', 'MAINTAIN']

watch(
  () => props.initialCode,
  (code) => {
    if (code) selectedCode.value = code
  }
)

const current = computed<ChannelAdminView | null>(
  () => props.channels.find((row) => row.channel_code === selectedCode.value) ?? null
)

const form = reactive({ channel_name: '', maintain_window: '', cost_version: '', remark: '' })

/** 切换渠道时把可改字段回填为当前值，避免把上一个渠道的值带到下一个。 */
watch(current, (value) => {
  form.channel_name = value?.channel_name ?? ''
  form.maintain_window = value?.maintain_window ?? ''
  form.cost_version = ''
  form.remark = ''
  statusTarget.value = value?.channel_status ?? ''
  errors.value = []
})

/*
 * 暴露给父级驱动。与 `ChannelCreateForm` 同一约定：
 * 动作按钮只有底栏一处，表单内部不再放提交按钮，
 * 避免全屏后出现"两组按钮、一个在中部一个在底部"（实测缺陷）。
 */
defineExpose({ submit, busy })

function submit(): void {
  errors.value = []
  const target = current.value
  if (!target) {
    errors.value = ['请先选择要编辑的渠道']
    return
  }
  if (!form.channel_name.trim()) errors.value = ['渠道名称不能为空']
  if (errors.value.length > 0) return
  void run(target)
}

async function run(target: ChannelAdminView): Promise<void> {
  busy.value = true
  try {
    const updated = await updateChannel(
      {
        channel_code: target.channel_code,
        channel_name: form.channel_name.trim(),
        maintain_window: form.maintain_window.trim() || target.maintain_window,
        // 留空 = 不修改默认成本版本；不得用接口配置版本冒充成本版本（会生成假版本）。
        cost_version: form.cost_version.trim() || '',
        remark: form.remark.trim()
      },
      createIdempotencyKey()
    )
    emit(
      'done',
      `渠道 ${updated.channel_code} 的变更已提交审批（当前仍为「${updated.status}」）。` +
        '审批通过后生效；字段级 diff 与审批单号会记入变更留痕。'
    )
  } catch (caught) {
    errors.value = [describeError(caught)]
  } finally {
    busy.value = false
  }
}

/** 错误文案统一走 shared，避免与其它页面口径不一致。 */
const describeError = describeRequestError

/** 状态变更放在编辑页内：与主档编辑同一对象、同一页面，不再占用列表操作列。 */
async function changeStatus(): Promise<void> {
  const target = current.value
  if (!target) return
  const next = statusTarget.value
  if (!next || next === target.channel_status) {
    errors.value = ['请选择与当前状态不同的目标状态']
    return
  }
  if (!window.confirm(`确认将渠道 ${target.channel_code} 从 ${target.channel_status} 变更为 ${next}？`
    + '下线前会校验路由摘除与在途清零。')) {
    return
  }
  statusBusy.value = true
  errors.value = []
  try {
    const updated = await changeChannelStatus(
      { channel_code: target.channel_code, status: next },
      createIdempotencyKey()
    )
    emit('done', `渠道 ${updated.channel_code} 已变更为「${updated.status}」`)
  } catch (caught) {
    errors.value = [describeError(caught)]
  } finally {
    statusBusy.value = false
  }
}
</script>

<template>
  <div class="edit">
    <PayPageState
      v-if="props.channels.length === 0"
      state="empty"
      title="还没有任何渠道档案，因此没有可编辑的对象"
      description="渠道需先通过「新建渠道」建档（走审批）后才会出现在这里。建档不等于能收款，还要继续完成通道商协议登记与号源上线。"
    />

    <template v-else>
      <label class="field picker">
        <span>选择渠道</span>
        <select v-model="selectedCode">
          <option value="">请选择要编辑的渠道</option>
          <option v-for="row in props.channels" :key="row.channel_code" :value="row.channel_code">
            {{ row.channel_code }} · {{ row.channel_name }}
          </option>
        </select>
      </label>

      <PayPageState
        v-if="!selectedCode"
        state="empty"
        title="请先选择一个渠道再编辑"
        description="编辑按渠道维度进行：编码、类型与适配器实现创建后不可改，因此必须先定位到具体渠道，才能判断哪些字段可改。"
      />

      <template v-else-if="current">
        <section class="card">
          <h2 class="card__title">不可修改的字段（只读展示）</h2>
          <dl class="locked">
            <div>
              <dt>渠道编码</dt>
              <dd class="mono">{{ current.channel_code }}</dd>
            </div>
            <div>
              <dt>渠道类型</dt>
              <dd>{{ current.channel_type }}</dd>
            </div>
            <div>
              <dt>SPI 适配器实现</dt>
              <dd>
                <PayStatusTag
                  :kind="'app'"
                  :code="current.adapter_ready ? 'ACTIVE' : 'DISABLED'"
                />
                <span class="locked__note">
                  {{ current.adapter_ready ? '已实现，可以新建号源' : '未实现，禁止新建号源' }}
                </span>
              </dd>
            </div>
            <div>
              <dt>当前状态</dt>
              <dd>{{ statusLabel('channelStatus', current.channel_status) }}</dd>
            </div>
            <div>
              <dt>证书最早到期日</dt>
              <dd>{{ formatDate(current.cert_expire_date) }}</dd>
            </div>
            <div>
              <dt>号源数 / 在线号源数</dt>
              <dd class="tabular">{{ current.source_count }} / {{ current.online_source_count }}</dd>
            </div>
          </dl>
          <p class="locked__out">
            要更换渠道类型或适配器实现，唯一合法路径是<strong>新建渠道并迁移号源</strong>：
            编码已写进历史交易、对账文件与审计日志，原地改会让过去两年的账无法解释。
          </p>
          <p v-if="!current.adapter_ready" class="locked__block">
            该渠道的适配器未实现，因此<strong>禁止新建号源</strong>；已有号源只允许停用。
          </p>
        </section>

        <form class="card" @submit.prevent="submit">
          <h2 class="card__title">可修改的字段</h2>

          <div v-if="errors.length > 0" class="alert" role="alert">
            <p v-for="item in errors" :key="item">{{ item }}</p>
          </div>

          <div class="grid">
            <label class="field">
              <span>渠道名称</span>
              <input v-model="form.channel_name" :disabled="props.readonly" />
            </label>
            <label class="field">
              <span>维护窗口</span>
              <input
                v-model="form.maintain_window"
                placeholder="如 每日 03:00–04:00"
                :disabled="props.readonly"
              />
            </label>
            <label class="field">
              <span>默认成本版本（改动会生成新版本）</span>
              <input
                v-model="form.cost_version"
                :placeholder="`当前 ${current.api_version}`"
                :disabled="props.readonly"
              />
            </label>
          </div>

          <label class="field">
            <span>备注</span>
            <textarea v-model="form.remark" rows="3" :disabled="props.readonly" />
          </label>

          <section v-if="props.canStatus" class="status-change">
            <h3 class="card__subtitle">渠道状态</h3>
            <p class="foot-note">
              当前状态：<strong>{{ statusLabel('channelStatus', current.channel_status) }}</strong>。下线前必须先摘路由并等在途清零，
      否则在途交易会瞬间失败；维护中新单返回明确维护错误。
            </p>
            <div class="actions">
              <select v-model="statusTarget" class="status-select" :disabled="props.readonly || statusBusy">
                <option v-for="item in STATUS_OPTIONS" :key="item" :value="item">{{ statusLabel('channelStatus', item) }}</option>
              </select>
              <button
                type="button"
                class="button is-ghost"
                :disabled="props.readonly || statusBusy"
                @click="changeStatus"
              >
                {{ statusBusy ? '变更中…' : '变更状态' }}
              </button>
            </div>
          </section>

          <p class="foot-note">
            能力矩阵、状态码映射、接口配置版本的变更在对应台账页提交，同样走审批；
            本页只覆盖渠道主档字段。
          </p>
        </form>
      </template>
    </template>
  </div>
</template>

<style scoped>
.edit {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.picker {
  max-width: 360px;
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

.locked {
  display: grid;
  gap: var(--space-2) var(--space-5);
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  margin: 0;
}

.locked > div {
  display: grid;
  gap: var(--space-1);
  grid-template-columns: 132px minmax(0, 1fr);
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--border);
}

.locked dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.locked dd {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-body);
  word-break: break-all;
}

.locked__note {
  margin-left: var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label);
}

.mono {
  font-family: var(--font-mono);
}

.locked__out,
.locked__block {
  padding: var(--space-3);
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--panel-2);
  border-left: 3px solid var(--accent);
  border-radius: var(--radius-sm);
}

.locked__block {
  color: var(--warn);
  background: var(--warn-soft);
  border-left-color: var(--warn);
}

.locked__out strong,
.locked__block strong {
  font-weight: 600;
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
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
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

:deep(.field textarea) {
  min-height: 72px;
}

.status-change {
  padding-top: var(--space-3);
  margin-top: var(--space-3);
  border-top: 1px dashed var(--border);
}

.card__subtitle {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-size: var(--text-section);
}

.status-change .actions {
  gap: var(--space-2);
  align-items: center;
  justify-content: flex-start;
  margin-top: var(--space-2);
}

.status-select {
  height: 32px;
  padding: 0 8px;
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}
</style>
