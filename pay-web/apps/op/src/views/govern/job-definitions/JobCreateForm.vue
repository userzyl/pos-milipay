<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import {
  CATEGORY_OPTIONS,
  DIMENSION_OPTIONS,
  checkCron,
  type JobCreatePayload
} from '@/api/job-definition'

/**
 * 新建任务定义表单（`JobDefinitionsView` 子组件，需求 §15.4）。
 *
 * 字段与后端 `CreateCommand` 一一对应：category / financial / dimension / cron_expr /
 * timeout_seconds / alarm_group 等，全部 snake_case。
 * - **6 位 cron** 必填（5 位会被解析成完全不同的触发时刻）；
 * - **处置手册必填**——告警来了没人知道怎么处置，等于没有告警；
 * - **分片维度 `dimension` 创建后不可改**：后端 EditCommand 没有该字段，也没有 `shard_total`，
 *   因此这里不再放"分片数"输入框，只把纪律写成说明；
 * - 资金类必须双人（提交人 ≠ 确认人），后端会用当前登录人覆盖 submitter。
 */
const props = defineProps<{
  /** 当前登录账号 id，用于本地拦截"自己确认自己" */
  submitterId: string
}>()

const emit = defineEmits<{
  submit: [payload: JobCreatePayload]
  cancel: []
}>()

const draft = reactive({
  job_code: '',
  job_name: '',
  category: 'TRADE',
  financial: false,
  dimension: 'CHANNEL',
  cron_expr: '0 */5 * * * ?',
  timeout_seconds: '600',
  retry_times: '2',
  retry_backoff_seconds: '60',
  alarm_group: '',
  handbook_url: '',
  owner: '',
  remark: '',
  confirmer: ''
})

const formErrors = ref<readonly string[]>([])
const cronCheck = computed(() => checkCron(draft.cron_expr))

function isNonNegative(value: string): boolean {
  const number = Number(value)
  return Number.isSafeInteger(number) && number >= 0
}

function submit(): void {
  const found: string[] = []
  if (!/^[A-Z0-9-]{3,24}$/.test(draft.job_code.trim())) {
    found.push('任务编码必须是 3-24 位大写字母、数字或连字符（创建后不可改）')
  }
  if (!draft.job_name.trim()) found.push('任务名称必填')
  if (!cronCheck.value.ok) found.push(cronCheck.value.reason)
  if (!draft.handbook_url.trim()) {
    found.push('处置手册链接必填——告警来了没人知道怎么处置，等于没有告警')
  }
  if (!draft.alarm_group.trim()) found.push('告警接收组必填')
  if (!Number.isSafeInteger(Number(draft.timeout_seconds)) || Number(draft.timeout_seconds) < 1) {
    found.push('超时秒数必须是正整数（后端字段 timeout_seconds）')
  }
  if (!isNonNegative(draft.retry_times)) found.push('重试次数必须是非负整数')
  if (!isNonNegative(draft.retry_backoff_seconds)) found.push('重试退避秒数必须是非负整数')
  if (draft.financial) {
    if (!draft.confirmer.trim()) {
      found.push('资金类任务必须填确认人账号（提交人 ≠ 确认人）')
    } else if (props.submitterId && draft.confirmer.trim() === props.submitterId) {
      found.push('资金类任务不能由提交人自己确认，请换一个确认人账号')
    }
  }
  formErrors.value = found
  if (found.length > 0) return

  emit('submit', {
    job_code: draft.job_code.trim().toUpperCase(),
    job_name: draft.job_name.trim(),
    category: draft.category,
    financial: draft.financial,
    dimension: draft.dimension,
    cron_expr: draft.cron_expr.trim(),
    timeout_seconds: Number(draft.timeout_seconds),
    retry_times: Number(draft.retry_times),
    retry_backoff_seconds: Number(draft.retry_backoff_seconds),
    alarm_group: draft.alarm_group.trim(),
    handbook_url: draft.handbook_url.trim(),
    owner: draft.owner.trim(),
    remark: draft.remark.trim(),
    // 后端会用当前登录人覆盖 submitter；这里显式带上登录账号，避免表单与服务端口径分叉。
    submitter: props.submitterId,
    confirmer: draft.financial ? draft.confirmer.trim() : ''
  })
}
</script>

<template>
  <form class="card" @submit.prevent="submit">
    <h2 class="card__title">新建任务定义</h2>
    <p class="card__note">
      字段对齐后端 CreateCommand：<strong>category / financial / dimension / cron_expr / timeout_seconds / alarm_group</strong>。
      分片维度创建后不可改（后端无分片数字段，变更需发版）；
      <strong>无处置手册不得保存</strong>——告警来了没人知道怎么处置，等于没有告警。
    </p>

    <div v-if="formErrors.length > 0" class="alert" role="alert">
      <p v-for="item in formErrors" :key="item">{{ item }}</p>
    </div>

    <div class="grid">
      <label class="field">
        <span>任务编码（创建后不可改）</span>
        <input v-model="draft.job_code" placeholder="如 T-39" />
      </label>
      <label class="field">
        <span>名称</span>
        <input v-model="draft.job_name" placeholder="如 分账结果补偿" />
      </label>
      <label class="field">
        <span>类别 category</span>
        <select v-model="draft.category">
          <option v-for="item in CATEGORY_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}（{{ item.value }}）
          </option>
        </select>
      </label>
      <label class="field">
        <span>资金属性 financial</span>
        <select v-model="draft.financial">
          <option :value="false">非资金类</option>
          <option :value="true">资金类（默认停用，须双人复核才可启用）</option>
        </select>
      </label>
      <label class="field">
        <span>分片维度 dimension（创建后不可改）</span>
        <select v-model="draft.dimension">
          <option v-for="item in DIMENSION_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}（{{ item.value }}）
          </option>
        </select>
      </label>
      <label class="field">
        <span>cron_expr（6 位：秒 分 时 日 月 周）</span>
        <input v-model="draft.cron_expr" placeholder="0 */5 * * * ?" />
        <small :class="cronCheck.ok ? 'ok' : 'bad'">{{ cronCheck.reason }}</small>
      </label>
      <label class="field">
        <span>超时 timeout_seconds（秒）</span>
        <input v-model="draft.timeout_seconds" inputmode="numeric" />
      </label>
      <label class="field">
        <span>失败重试 retry_times</span>
        <input v-model="draft.retry_times" inputmode="numeric" />
      </label>
      <label class="field">
        <span>重试退避 retry_backoff_seconds（秒）</span>
        <input v-model="draft.retry_backoff_seconds" inputmode="numeric" />
      </label>
      <label class="field">
        <span>告警接收组 alarm_group</span>
        <input v-model="draft.alarm_group" placeholder="如 pay-oncall" />
      </label>
      <label class="field">
        <span>负责人 owner</span>
        <input v-model="draft.owner" placeholder="如 ops.wang" />
      </label>
      <label class="field">
        <span>处置手册 handbook_url（必填）</span>
        <input v-model="draft.handbook_url" placeholder="https://" />
      </label>
      <label v-if="draft.financial" class="field">
        <span>提交人 submitter（当前登录账号；服务端以登录身份为准）</span>
        <input :value="props.submitterId" disabled />
      </label>
      <label v-if="draft.financial" class="field">
        <span>确认人账号 confirmer（不得与提交人相同）</span>
        <input v-model="draft.confirmer" placeholder="另一名有权限的账号 id" />
      </label>
      <label class="field">
        <span>备注 remark（可选）</span>
        <input v-model="draft.remark" />
      </label>
    </div>

    <footer class="actions">
      <button type="submit" class="button">创建（资金类默认停用）</button>
      <button type="button" class="button is-ghost" @click="emit('cancel')">取消</button>
    </footer>
  </form>
</template>

<style scoped>
.card {
  padding: var(--space-4) var(--space-5);
  margin-top: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.card__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.card__note {
  margin: 0 0 var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}

.grid {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
}

.ok {
  color: var(--up);
  font-size: 11px;
}

.bad {
  color: var(--warn);
  font-size: 11px;
}

.alert {
  padding: var(--space-2) var(--space-3);
  margin-bottom: var(--space-3);
  color: var(--down);
  font-size: var(--text-label);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.alert p {
  margin: 0;
}

.actions {
  display: flex;
  gap: var(--space-2);
  margin-top: var(--space-3);
}
</style>
