<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayPageState , PayModal, } from '@pos-web/ui'
import {
  generateAdminSettlement,
  SETTLE_CYCLE_LABEL,
  type SettleCycle,
  type SettleGenerateResult
} from '@/api/settle'

/**
 * 结算单生成（§10.3 第一段）。
 *
 * 为什么单独做这个入口：原来只有「复核」，没有「生成」——
 * 系统里只能确认别人已经造好的结算单，资金链断在第一天。
 *
 * 三个设计决定：
 * 1. **周期必须显式选**：D1 与 T+1 是两个不同计日基准，渠道对账延迟时会分离。
 *    给默认值等于替运营承担了"以哪个为准"的判断，出错后无法追溯。
 * 2. **阻断时必须逐条列出差什么**：只回"不能生成"，运营无法知道去补哪一项。
 * 3. **生成后不自动复核**：生成与复核是两个人的事，界面不提供"一键到底"。
 */
const props = defineProps<{
  /** 可选租户（来自列表已加载的租户集合）。 */
  readonly tenants: readonly { tenant_id: string; tenant_name: string }[]
  readonly readonly: boolean
}>()

const emit = defineEmits<{ done: [message: string] }>()

/** 错误文案：带 request_id，便于对日志定位。 */
function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

const open = ref(false)
const busy = ref(false)
const actionError = ref('')
const result = ref<SettleGenerateResult | null>(null)
/** 幂等键在点击那一刻生成并存住：重试复用，避免"超时但已生成"造成两张单。 */
const idemKey = ref('')

const draft = reactive({
  tenant_id: '',
  period: '',
  cycle: 'D1' as SettleCycle,
  cycle_n: 3
})

const needN = computed(() => draft.cycle === 'TN')
const canSubmit = computed(
  () => !props.readonly && !!draft.tenant_id && !!draft.period && (!needN.value || draft.cycle_n >= 1)
)

function openForm(): void {
  open.value = true
  actionError.value = ''
  result.value = null
  idemKey.value = ''
  draft.tenant_id = ''
  draft.period = ''
  draft.cycle = 'D1'
  draft.cycle_n = 3
}

async function submit(): Promise<void> {
  actionError.value = ''
  if (!canSubmit.value) {
    actionError.value = '租户、账期、结算周期都必须填写'
    return
  }
  if (!idemKey.value) idemKey.value = createIdempotencyKey()
  busy.value = true
  try {
    const res = await generateAdminSettlement(
      {
        tenant_id: draft.tenant_id,
        period: draft.period,
        cycle: draft.cycle,
        cycle_n: needN.value ? draft.cycle_n : null
      },
      idemKey.value
    )
    result.value = res
    if (!res.blocked) {
      emit('done', `结算单 ${res.settle_no ?? ''} 已生成（已计算），复核通过后才可划付`)
    }
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}

const failedCount = computed(
  () => result.value?.prechecks.filter((item) => !item.passed).length ?? 0
)
</script>

<template>
  <section class="gen">
    <div class="gen__head">
      <h3 class="gen__title">生成结算单</h3>
      <button v-if="!open && !props.readonly" type="button" class="button" @click="openForm">
        生成结算单
      </button>
    </div>
    <p v-if="!open && !props.readonly" class="gen__hint">
      结算单流程为「生成 → 复核 → 划付」。生成前会校验对账完成度、最低结算额与冻结占用，
      任一项不通过即阻断并给出原因。
    </p>

    <PayModal
      :open="open"
      title="生成结算单"
      subtitle="生成前会校验对账完成度、最低结算额与冻结占用，任一项不通过即阻断并给出原因。"
      width="md"
      @close="open = false"
    >
      <form class="gen__form" @submit.prevent="submit">
      <label class="field">
        <span>租户</span>
        <select v-model="draft.tenant_id">
          <option value="">请选择</option>
          <option v-for="item in props.tenants" :key="item.tenant_id" :value="item.tenant_id">
            {{ item.tenant_name }}（{{ item.tenant_id }}）
          </option>
        </select>
      </label>
      <label class="field">
        <span>账期</span>
        <input v-model="draft.period" placeholder="YYYY-MM，如 2026-11" />
      </label>
      <label class="field">
        <span>结算周期（计日基准）</span>
        <select v-model="draft.cycle">
          <option v-for="(label, code) in SETTLE_CYCLE_LABEL" :key="code" :value="code">
            {{ label }}
          </option>
        </select>
      </label>
      <label v-if="needN" class="field">
        <span>T+N 的 N</span>
        <input v-model.number="draft.cycle_n" inputmode="numeric" />
      </label>

      <p class="gen__note">
        D 指交易日，T 指该批次渠道对账完成日。两者分离时<strong>以较晚者为准</strong>，
        所以周期必须显式选择，系统不替运营猜。
      </p>

      <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

      <div class="gen__actions">
        <button type="submit" class="button" :disabled="busy || !canSubmit">
          {{ busy ? '生成中…' : '生成' }}
        </button>
        <button type="button" class="button is-ghost" @click="open = false">取消</button>
      </div>
    </form>
    </PayModal>

    <div v-if="result" class="gen__result">
      <p v-if="result.blocked" class="page__error" role="alert">{{ result.block_reason }}</p>
      <p v-else class="page__hint">
        已生成结算单 <strong>{{ result.settle_no }}</strong>，当前状态「已计算」。
        复核通过后才可划付；划付为双人复核，不设金额阈值。
      </p>

      <ul class="gen__checks">
        <li v-for="item in result.prechecks" :key="item.key" :class="item.passed ? 'ok' : 'bad'">
          <span class="gen__mark">{{ item.passed ? '✓' : '✗' }}</span>
          <span class="gen__label">{{ item.label }}</span>
          <span class="gen__detail">{{ item.detail }}</span>
        </li>
      </ul>
      <p v-if="result.blocked" class="gen__count">
        共 {{ failedCount }} 项未通过，处理后可重新生成。
      </p>
    </div>

    <PayPageState
      v-if="props.readonly"
      state="forbidden"
      text="当前账号没有生成结算单的权限：生成属于资金动作，需要结算写入权限"
    />
  </section>
</template>

<style scoped>
.gen {
  margin-bottom: var(--space-5);
}

.gen__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
}

.gen__title {
  margin: 0;
  font-size: var(--font-size-md);
  font-weight: 600;
}

.gen__hint {
  margin: var(--space-1) 0 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-sm);
}

.gen__form {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: var(--space-3);
  margin-top: var(--space-3);
}

.gen__note {
  grid-column: 1 / -1;
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-sm);
}

.gen__actions {
  grid-column: 1 / -1;
  display: flex;
  gap: var(--space-2);
}

.gen__result {
  margin-top: var(--space-3);
}

.gen__checks {
  margin: var(--space-2) 0 0;
  padding: 0;
  list-style: none;
  display: grid;
  gap: var(--space-1);
}

.gen__checks li {
  display: grid;
  grid-template-columns: 20px 160px 1fr;
  gap: var(--space-2);
  font-size: var(--font-size-sm);
}

.gen__checks .ok .gen__mark {
  color: var(--color-success);
}

.gen__checks .bad .gen__mark {
  color: var(--color-warn);
}

.gen__detail {
  color: var(--color-text-secondary);
}

.gen__count {
  margin: var(--space-2) 0 0;
  font-size: var(--font-size-sm);
  color: var(--color-warn);
}
</style>
