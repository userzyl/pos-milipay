<script setup lang="ts">
import { reactive } from 'vue'
import type { JobEditPayload } from '@/api/job-definition'

/**
 * 修改任务定义（`JobDefinitionsView` 子组件，需求 §15.4）。
 *
 * 字段严格等于后端 `EditCommand` 白名单：job_code / cron_expr / timeout_seconds /
 * retry_times / retry_backoff_seconds / alarm_group / owner / op_no / submitter / confirmer。
 * **没有 dimension 输入框**：后端不接受该字段，分片维度变更必须发版。
 *
 * 资金类改 cron 必须提供审批单号 op_no 与不同账号的 confirmer；
 * 由父页面做硬校验并把错误回传到这里，避免表单与页面各判一套。
 */
const props = defineProps<{
  jobCode: string
  cronExpr: string
  timeoutSeconds: number
  retryTimes: number
  retryBackoffSeconds: number
  alarmGroup: string
  owner: string
  financial: boolean
  submitterId: string
  busy: boolean
  errors: readonly string[]
}>()

const emit = defineEmits<{
  submit: [payload: JobEditPayload]
  cancel: []
}>()

const draft = reactive({
  cron_expr: props.cronExpr,
  timeout_seconds: String(props.timeoutSeconds),
  retry_times: String(props.retryTimes),
  retry_backoff_seconds: String(props.retryBackoffSeconds),
  alarm_group: props.alarmGroup,
  owner: props.owner,
  op_no: '',
  confirmer: ''
})

function submit(): void {
  emit('submit', {
    job_code: props.jobCode,
    cron_expr: draft.cron_expr.trim(),
    timeout_seconds: Number(draft.timeout_seconds),
    retry_times: Number(draft.retry_times),
    retry_backoff_seconds: Number(draft.retry_backoff_seconds),
    alarm_group: draft.alarm_group.trim(),
    owner: draft.owner.trim(),
    op_no: draft.op_no.trim(),
    submitter: props.submitterId,
    confirmer: props.financial ? draft.confirmer.trim() : ''
  })
}
</script>

<template>
  <form class="card" @submit.prevent="submit">
    <h2 class="card__title">修改 {{ props.jobCode }} 的调度配置</h2>
    <p class="card__note">
      只改后端 EditCommand 允许的白名单字段。分片维度（dimension）不在此处修改——后端不接收该字段，变更需发版。
      资金类任务改 cron 须审批单号 op_no + 双人确认，提交人由服务端按当前登录人填入。
    </p>

    <div v-if="props.errors.length > 0" class="alert" role="alert">
      <p v-for="item in props.errors" :key="item">{{ item }}</p>
    </div>

    <div class="grid">
      <label class="field">
        <span>cron_expr（6 位：秒 分 时 日 月 周）</span>
        <input v-model="draft.cron_expr" placeholder="0 */5 * * * ?" />
      </label>
      <label class="field">
        <span>timeout_seconds（秒）</span>
        <input v-model="draft.timeout_seconds" inputmode="numeric" />
      </label>
      <label class="field">
        <span>retry_times</span>
        <input v-model="draft.retry_times" inputmode="numeric" />
      </label>
      <label class="field">
        <span>retry_backoff_seconds（秒）</span>
        <input v-model="draft.retry_backoff_seconds" inputmode="numeric" />
      </label>
      <label class="field">
        <span>alarm_group</span>
        <input v-model="draft.alarm_group" placeholder="如 pay-oncall" />
      </label>
      <label class="field">
        <span>owner（后端收到非 null 就会覆盖，请保留原值）</span>
        <input v-model="draft.owner" placeholder="如 ops.wang" />
      </label>
      <label v-if="props.financial" class="field">
        <span>审批单号 op_no（资金类改 cron 必填）</span>
        <input v-model="draft.op_no" placeholder="如 OP-2026-001" />
      </label>
      <label v-if="props.financial" class="field">
        <span>提交人 submitter（当前登录账号；服务端以登录身份为准）</span>
        <input :value="props.submitterId" disabled />
      </label>
      <label v-if="props.financial" class="field">
        <span>确认人账号 confirmer（不得与提交人相同）</span>
        <input v-model="draft.confirmer" placeholder="另一名有权限的账号 id" />
      </label>
    </div>

    <footer class="actions">
      <button type="button" class="button is-ghost" @click="emit('cancel')">取消</button>
      <button type="submit" class="button" :disabled="props.busy">提交编辑</button>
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
  justify-content: flex-end;
  margin-top: var(--space-3);
}
</style>
