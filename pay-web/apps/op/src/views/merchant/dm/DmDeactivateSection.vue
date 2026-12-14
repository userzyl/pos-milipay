<script setup lang="ts">
import { computed } from 'vue'
import { deactivateBlockers, type DmDeactivateReadinessView } from '@/api/dm-admin'
import DmDeactivateBlockers from './DmDeactivateBlockers.vue'

/**
 * 停用动作区（`DmDeactivatePanel` 子组件）。
 *
 * 停用这一块有三个必须同时成立的条件，缺一就会被拒：
 * ① 合单已关闭、在途已处理（三项前置清零，见 `DmDeactivateBlockers`）；
 * ② 原因至少 5 个字——审批要据此判断是否合规处置，不能只写「停用」；
 * ③ 操作者有停用权限。
 *
 * 而"能不能点"只是前端闸门；真正的拒绝在服务端，两侧口径都由 `deactivateBlockers()` 给出。
 */
const props = defineProps<{
  readiness: DmDeactivateReadinessView
  readAt: string
  canDeactivate: boolean
  busy: boolean
}>()

const reason = defineModel<string>('reason', { required: true })
const emit = defineEmits<{ submit: [] }>()

/** 阻断项口径由 `deactivateBlockers()` 统一给出：页面与 fixtures（后端）共用一份，避免两侧不一致。 */
const blockerCount = computed(
  () =>
    deactivateBlockers({
      combine_enabled: props.readiness.combine_enabled,
      in_transit_combine_count: props.readiness.in_transit_combine_count,
      open_refund_count: props.readiness.open_refund_count
    }).length
)

const reasonTooShort = computed(() => reason.value.trim().length < 5)
const canSubmit = computed(
  () => !props.busy && props.canDeactivate && blockerCount.value === 0 && !reasonTooShort.value
)
</script>

<template>
  <div>
    <DmDeactivateBlockers :readiness="readiness" :read-at="readAt" />

    <label class="field">
      <span>停用原因（至少 5 个字）</span>
      <textarea v-model="reason" placeholder="如：商户提交停用申请，配合合规检查" />
    </label>
    <p v-if="reasonTooShort && reason !== ''" class="page__info">
      还差 {{ 5 - reason.trim().length }} 个字。审批要据此判断是否合规处置。
    </p>

    <div v-if="canDeactivate" class="pane__actions">
      <button type="button" class="button is-danger" :disabled="!canSubmit" @click="emit('submit')">
        {{ busy ? '提交中' : '确认停用' }}
      </button>
    </div>
    <p class="note">
      停用后：新交易、新进件、新号源、新应用、配置变更、费率调整、密钥变更全部拒绝；
      <strong>退款、对账、在途处理、记账与结算四项仍可用</strong>——停用不免除义务。
    </p>
  </div>
</template>

<style scoped>
.note {
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}

.note strong {
  color: var(--warn);
}
</style>
