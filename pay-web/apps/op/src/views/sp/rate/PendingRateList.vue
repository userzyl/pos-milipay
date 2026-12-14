<script setup lang="ts">
import { computed, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { rateStatusView } from './rate-status'
import { effectRateVersion, rollbackRateVersion, type RateVersion } from '@/api/rate'
import { session } from '@/stores/instance'

/**
 * 在途调价（需求 §5.7.3 第 4 步 + §5.7.6 回滚）。
 *
 * 为什么把它从抽屉里拿出来：生效与回滚都需要**版本号**作为凭据，
 * 而版本号只有列表里才有。把它留在抽屉里会变成"关掉抽屉就找不到了"。
 *
 * 两条硬规则在这一屏上必须看得见：
 * - 「审批中」的行不出现「生效」按钮——审批通过只代表允许执行；
 * - 「回滚」不删除新版本，而是生成一个把值改回旧值的新版本。
 */
const props = defineProps<{
  rows: readonly RateVersion[]
}>()

const emit = defineEmits<{ refresh: [] }>()

const auth = session().auth
const readonly = auth.readonly === true
const canEffect = auth.can('rate.version.effect') && !readonly
const canRollback = auth.can('rate.version.rollback') && !readonly

const busy = ref(false)
const actionError = ref('')
const actionNotice = ref('')

/** 只列在途的两种态；已生效/已失效属于台账，去版本台账页签看。 */
const pending = computed(() =>
  props.rows.filter((row) => row.status === 'APPROVING' || row.status === 'PENDING_EFFECT')
)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string'
        ? `（request_id：${caught.requestId}）`
        : ''
    return `${caught.message}${requestId}`
  }
  return '操作失败，请稍后重试'
}

async function effect(versionNo: string): Promise<void> {
  if (
    !window.confirm(
      `确认让版本 ${versionNo} 立即生效？\n` +
        '生效后新订单按下单时刻取新费率快照；历史订单金额不变，不重算。'
    )
  ) {
    return
  }
  actionError.value = ''
  actionNotice.value = ''
  busy.value = true
  try {
    const result = await effectRateVersion({ version_no: versionNo }, createIdempotencyKey())
    actionNotice.value =
      `版本 ${result.version_no} 已生效（生效时间 ${result.effective_from}）。` +
      '此后新订单按新费率计费，历史订单不受影响。'
    emit('refresh')
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}

async function rollback(versionNo: string): Promise<void> {
  const reason = window.prompt(
    `回滚版本 ${versionNo} 的原因（至少 2 个字）。\n` +
      '注意：回滚不会删除新版本，而是生成一个把值改回旧值的新版本，版本链保持完整可审计。'
  )
  if (reason === null) return
  if (reason.trim().length < 2) {
    actionError.value = '回滚原因至少 2 个字'
    return
  }
  actionError.value = ''
  actionNotice.value = ''
  busy.value = true
  try {
    const result = await rollbackRateVersion(
      { version_no: versionNo, reason: reason.trim() },
      createIdempotencyKey()
    )
    actionNotice.value =
      `已生成回滚版本 ${result.version_no}（回滚自 ${result.rollback_from}），` +
      '旧版本仍保留在台账中，可追溯。'
    emit('refresh')
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section class="pending">
    <header class="pending__head">
      <h3 class="pending__title">在途调价</h3>
      <span class="pending__note">同一对象不允许并存两个待生效版本</span>
    </header>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="actionNotice" class="page__info" role="status">{{ actionNotice }}</p>

    <ul v-if="pending.length > 0" class="pending__list">
      <li v-for="version in pending" :key="version.version_no" class="pending__item">
        <span class="pending__version">{{ version.version_no }}</span>
        <span class="pending__target">{{ version.target_name }}</span>
        <span class="pending__dim">{{ version.dimension_value }}</span>
        <span class="tag" :class="`is-${rateStatusView(version.status).tone}`">
          {{ rateStatusView(version.status).label }}
        </span>
        <span class="pending__rate tabular">{{ version.rate_display }}</span>
        <button
          v-if="canEffect && version.status === 'PENDING_EFFECT'"
          type="button"
          class="link-button"
          :disabled="busy"
          @click="effect(version.version_no)"
        >
          生效
        </button>
        <button
          v-if="canRollback"
          type="button"
          class="link-button"
          :disabled="busy"
          @click="rollback(version.version_no)"
        >
          回滚
        </button>
        <span v-if="version.status === 'APPROVING'" class="pending__why">
          审批中：通过后才可执行生效
        </span>
      </li>
    </ul>

    <p v-else class="pending__empty">
      当前没有审批中或待生效的调价单。
      <span class="pending__empty-note">
        提交调价后会先进入「审批中」；审批通过转「待生效」，此时才出现「生效」按钮。
        已生效与已失效的版本请到「费率版本台账」查看。
      </span>
    </p>
  </section>
</template>

<style scoped>
.pending {
  padding: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.pending__head {
  display: flex;
  gap: var(--space-3);
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.pending__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.pending__note {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.pending__list {
  padding: 0;
  margin: 0;
  list-style: none;
}

.pending__item {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
  padding: var(--space-2) 0;
  border-top: 1px solid var(--border);
}

.pending__version {
  color: var(--ink-2);
  font-family: var(--font-mono);
  font-size: var(--text-label);
}

.pending__target {
  color: var(--ink-1);
  font-size: var(--text-body);
}

.pending__dim {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
}

.pending__rate {
  margin-left: auto;
  color: var(--ink-1);
  font-weight: 500;
  font-size: var(--text-body);
}

.tag {
  display: inline-block;
  padding: 0 var(--space-2);
  color: var(--ink-3);
  font-weight: 500;
  font-size: var(--text-label);
  line-height: 22px;
  white-space: nowrap;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.tag.is-success {
  color: var(--up);
  background: var(--up-soft);
}

.tag.is-processing {
  color: var(--info);
  background: var(--info-soft);
}

.tag.is-warning {
  color: var(--warn);
  background: var(--warn-soft);
}

.tag.is-error {
  color: var(--down);
  background: var(--down-soft);
}

.pending__why {
  color: var(--warn);
  font-size: var(--text-label-sm);
}

.pending__empty {
  padding: var(--space-4) 0 var(--space-1);
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
}

.pending__empty-note {
  display: block;
  margin-top: var(--space-2);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
