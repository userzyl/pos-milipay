<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { createIdempotencyKey, describeRequestError, formatFen } from '@pos-web/shared'
import {
  allocateQuota,
  fetchAllocationQuota,
  type AllocationBySource,
  type AllocationQuota,
  type AllocationRow
} from '@/api/allocation'

/**
 * 分配额度（机动池与回收页签子组件，需求 §4.10.4）。
 *
 * 载荷严格按后端 `SourceGrantRequest`：{source_no,mch_no,tenant_id,scene,requested_fen}。
 * tenant_id 是**商户所属租户**，不是当前登录账号租户——必须显式填写，不臆造。
 *
 * 后端 grant 只回 `SourceAllocationVo`，不回分配后的三个额度数；因此成功后
 * 必须二次调 `/allocation/quota` 才能展示「已分配 / 剩余可分配 / 机动池」。
 */
const props = defineProps<{
  rows: readonly AllocationBySource[]
  readonly: boolean
}>()

const emit = defineEmits<{ refresh: [] }>()

const form = reactive({
  source_no: '',
  mch_no: '',
  tenant_id: '',
  scene: '',
  requested_fen: ''
})
const busy = ref(false)
const error = ref('')
const result = ref<AllocationRow | null>(null)
const quotaAfter = ref<AllocationQuota | null>(null)
const quotaReadError = ref('')

const selected = computed(() => props.rows.find((row) => row.source_no === form.source_no) ?? null)

/** 单商户上限：仅在号源清单确实下发限额时才做前端提前拦；否则显示「未提供」。 */
const merchantCap = computed(() => {
  const row = selected.value
  if (!row || row.single_limit_fen === null || row.daily_limit_fen === null) return null
  return Math.min(row.single_limit_fen, row.daily_limit_fen)
})

const requestedFen = computed(() => Number(form.requested_fen || '0'))

const quotaError = computed(() => {
  if (form.requested_fen === '') return ''
  if (!Number.isSafeInteger(requestedFen.value) || requestedFen.value <= 0) {
    return '额度必须是大于 0 的整数分'
  }
  const row = selected.value
  if (!row) return ''
  if (requestedFen.value > row.remaining_fen) {
    return (
      `超过剩余可分配 ${formatFen(row.remaining_fen)}` +
      `（已分配 ${formatFen(row.allocated_fen)}，机动池 ${formatFen(row.reserve_fen)} 不可分配）`
    )
  }
  if (merchantCap.value !== null && requestedFen.value > merchantCap.value) {
    return `超过单商户上限 ${formatFen(merchantCap.value)}（取单笔限额与日限额的较小者）`
  }
  return ''
})

const canSubmit = computed(
  () =>
    !props.readonly &&
    !busy.value &&
    selected.value !== null &&
    form.mch_no.trim() !== '' &&
    form.tenant_id.trim() !== '' &&
    Number.isSafeInteger(requestedFen.value) &&
    requestedFen.value > 0 &&
    quotaError.value === ''
)

/** 选号源变化就清掉上次结果，避免把 A 号源的回执误读成 B 号源的。 */
watch(
  () => form.source_no,
  () => {
    result.value = null
    quotaAfter.value = null
    quotaReadError.value = ''
    error.value = ''
  }
)

async function submit(): Promise<void> {
  if (!canSubmit.value) {
    error.value = quotaError.value || '请选择号源、填写商户号、租户号与申请额度'
    return
  }
  const scene = form.scene.trim() || null
  // 分配是授权关系变更，需二次确认（危险动作规范）。
  if (
    !window.confirm(
      `确认向商户 ${form.mch_no.trim()}（租户 ${form.tenant_id.trim()}）在号源 ${form.source_no} ` +
        `分配 ${formatFen(requestedFen.value)} 元？\n` +
        `场景：${scene ?? '不限场景'}。分配后该商户可用此号源收款，并记入分配审计。`
    )
  ) {
    return
  }
  busy.value = true
  error.value = ''
  quotaReadError.value = ''
  result.value = null
  quotaAfter.value = null
  const sourceNo = form.source_no
  try {
    result.value = await allocateQuota(
      {
        source_no: sourceNo,
        mch_no: form.mch_no.trim(),
        tenant_id: form.tenant_id.trim(),
        scene,
        requested_fen: requestedFen.value
      },
      createIdempotencyKey()
    )
    form.requested_fen = ''
    try {
      // grant 不返回额度三数：回读服务端最新配额后才能给运营核对扣减结果。
      quotaAfter.value = await fetchAllocationQuota(sourceNo)
    } catch {
      quotaReadError.value = '分配已成功，但额度回读失败，请刷新后核对'
    }
    emit('refresh')
  } catch (caught) {
    error.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="alloc">
    <h3 class="alloc__title">分配额度</h3>
    <p class="alloc__hint">
      分配是<strong>授权关系</strong>：分给商户的额度之和不得超过
      <strong>总额度 ×（1 − 机动比例）</strong>，机动池永远不可分配。
      <code>tenant_id</code> 填商户所属租户，不要用当前登录账号的租户代替。
    </p>

    <p v-if="readonly" class="alloc__readonly">只读浏览：当前会话无写权限，分配入口不出现。</p>

    <template v-else>
      <div class="form-grid is-inline">
        <label class="field">
          <span>号源</span>
          <select v-model="form.source_no">
            <option value="">请选择号源</option>
            <option v-for="row in rows" :key="row.source_no" :value="row.source_no">
              {{ row.source_no }} · {{ row.source_name }}
            </option>
          </select>
        </label>

        <label class="field">
          <span>商户号</span>
          <input v-model="form.mch_no" placeholder="如 M202600001" />
        </label>

        <label class="field">
          <span>租户号（商户所属）</span>
          <input v-model="form.tenant_id" placeholder="如 t200" />
        </label>

        <label class="field">
          <span>场景（留空=不限）</span>
          <input v-model="form.scene" placeholder="如 被扫" />
        </label>

        <label class="field">
          <span>本次申请（分）</span>
          <input v-model="form.requested_fen" inputmode="numeric" placeholder="整数分" />
        </label>

        <div class="form-actions">
          <button type="button" class="button" :disabled="!canSubmit" @click="submit">
            {{ busy ? '分配中' : '确认分配' }}
          </button>
        </div>
      </div>

      <!-- 三个数必须同时可见（需求 §4.10.4 原话） -->
      <dl v-if="selected" class="nums">
        <div>
          <dt>已分配</dt>
          <dd class="tabular">{{ formatFen(selected.allocated_fen) }}</dd>
        </div>
        <div>
          <dt>剩余可分配</dt>
          <dd class="tabular">{{ formatFen(selected.remaining_fen) }}</dd>
        </div>
        <div>
          <dt>本次申请</dt>
          <dd class="tabular">{{ form.requested_fen === '' ? '—' : formatFen(requestedFen) }}</dd>
        </div>
        <div>
          <dt>机动池（不可分配）</dt>
          <dd class="tabular">{{ formatFen(selected.reserve_fen) }}</dd>
        </div>
        <div>
          <dt>单商户上限</dt>
          <dd class="tabular">{{ merchantCap === null ? '未提供' : formatFen(merchantCap) }}</dd>
        </div>
      </dl>

      <p v-if="quotaError" class="alloc__warn" role="alert">{{ quotaError }}</p>

      <!-- 成功回执用 grant 的 VO；扣减后的三个数来自二次 quota 回读 -->
      <p v-if="result" class="alloc__ok" role="status">
        已分配 {{ formatFen(result.allocated_fen) }} 给商户 {{ result.mch_no }}
        （号源 {{ result.source_no }}，场景 {{ result.scene ?? '不限' }}）。
        <template v-if="quotaAfter">
          回读配额：已分配 <strong>{{ formatFen(quotaAfter.allocated_fen) }}</strong>，
          剩余可分配 <strong>{{ formatFen(quotaAfter.remaining_fen) }}</strong>，
          机动池 {{ formatFen(quotaAfter.total_quota_fen - quotaAfter.allocatable_fen) }}
          （不可分配）。
        </template>
      </p>
      <p v-if="quotaReadError" class="alloc__warn" role="alert">{{ quotaReadError }}</p>

      <p v-if="error" class="alloc__error" role="alert">{{ error }}</p>
    </template>
  </section>
</template>

<style scoped>
.alloc {
  padding: var(--space-3) var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.alloc__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.alloc__hint {
  max-width: 88ch;
  margin: 0 0 var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.alloc__hint strong {
  color: var(--ink-2);
}

.alloc__hint code {
  font-family: var(--font-mono);
}

.alloc__readonly {
  margin: 0;
  padding: var(--space-2) var(--space-3);
  color: var(--warn);
  font-size: var(--text-label);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.nums {
  display: grid;
  gap: var(--space-2) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  margin: var(--space-3) 0 0;
}

.nums dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.nums dd {
  margin: 2px 0 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.alloc__warn {
  margin: var(--space-2) 0 0;
  color: var(--warn);
  font-size: var(--text-label);
  line-height: 1.6;
}

.alloc__ok {
  margin: var(--space-3) 0 0;
  padding: var(--space-2) var(--space-3);
  color: var(--up);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-sm);
}

.alloc__error {
  margin: var(--space-2) 0 0;
  padding: var(--space-2) var(--space-3);
  color: var(--down);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}
</style>
