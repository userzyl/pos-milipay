<script setup lang="ts">
import { computed, reactive, watch } from 'vue'
import {
  EXPORT_IDEMPOTENT_MINUTES,
  EXPORT_TYPES,
  exportModeHint,
  resolveExportEndpoint
} from '@/api/export-center'

/**
 * 提交导出任务表单（需求 §3.12.3，按真实后端契约收敛）。
 *
 * 类型只列后端已开放的 10 个域端点；筛选字段按所选端点动态渲染，
 * 字段名与后端 DTO / @RequestParam 一一对应——后端会把这些字段原样写成
 * filterJson 落库，因此不再让运营手填一段无法校验的"筛选快照"。
 *
 * 预估行数只影响"同步还是异步"的提示，不参与请求：真正的阈值探测在服务端。
 */
const props = defineProps<{ busy: boolean; errors: string }>()
const emit = defineEmits<{
  submit: [
    payload: {
      export_type: string
      filters: Readonly<Record<string, string | undefined>>
      purpose: string
    }
  ]
}>()

const form = reactive({
  export_type: EXPORT_TYPES[0]?.code ?? 'TRADE',
  filters: {} as Record<string, string>,
  purpose: '',
  expected_rows: ''
})

const spec = computed(() => resolveExportEndpoint(form.export_type))
const fields = computed(() => spec.value?.fields ?? [])
const typeHint = computed(
  () => EXPORT_TYPES.find((meta) => meta.code === form.export_type)?.hint ?? ''
)
const modeHint = computed(() => exportModeHint(expectedRows()))

// 换类型就清掉上一域的筛选，避免把 mchNo 误当 channel_code 发出去。
watch(
  () => form.export_type,
  () => {
    form.filters = {}
  }
)

function expectedRows(): number | null {
  const raw = form.expected_rows.trim()
  if (!raw) return null
  const value = Number(raw)
  return Number.isFinite(value) && value >= 0 ? Math.floor(value) : null
}

function onSubmit(): void {
  if (props.busy) return
  const filters: Record<string, string | undefined> = {}
  for (const item of fields.value) {
    const key = item.input[0] ?? item.wire
    const value = form.filters[key]?.trim()
    if (value) filters[key] = value
  }
  emit('submit', {
    export_type: form.export_type,
    filters,
    purpose: form.purpose.trim()
  })
  form.filters = {}
  form.purpose = ''
  form.expected_rows = ''
}
</script>

<template>
  <form class="form-grid" @submit.prevent="onSubmit">
    <label class="field">
      <span>导出类型（后端已开放端点）</span>
      <select v-model="form.export_type">
        <option v-for="meta in EXPORT_TYPES" :key="meta.code" :value="meta.code">
          {{ meta.label }}
        </option>
      </select>
    </label>
    <label v-for="item in fields" :key="item.wire" class="field">
      <span>{{ item.label }}</span>
      <input
        v-model="form.filters[item.input[0] ?? item.wire]"
        :placeholder="item.placeholder"
      />
    </label>
    <label class="field">
      <span>导出用途（审计待后端接入）</span>
      <input v-model="form.purpose" placeholder="如 12 月对账差异排查" />
    </label>
    <label class="field">
      <span>预估行数（仅提示，不参与请求）</span>
      <input v-model="form.expected_rows" inputmode="numeric" placeholder="留空按异步处理" />
    </label>

    <div class="form-actions">
      <button type="submit" class="button" :disabled="busy">
        {{ busy ? '提交中…' : '提交导出任务' }}
      </button>
      <span class="hint">{{ modeHint.text }}</span>
    </div>

    <p class="hint is-wide">{{ typeHint }}</p>
    <p class="hint is-wide">
      筛选字段按后端域 DTO 原样提交并写入筛选快照；同一筛选 + 同一操作人
      {{ EXPORT_IDEMPOTENT_MINUTES }} 分钟内重复提交会收敛到同一任务。当前后端 DTO 不接收用途字段，用途暂不落审计（缺口已登记）。
    </p>
    <p v-if="errors" class="errors is-wide" role="alert">{{ errors }}</p>
  </form>
</template>

<style scoped>
.hint {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.hint.is-wide {
  grid-column: 1 / -1;
  margin: 0;
}

.errors {
  padding: var(--space-2) var(--space-3);
  margin: 0;
  color: var(--down);
  font-size: var(--text-label);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}
</style>
