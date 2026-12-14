<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayDrawer } from '@pos-web/ui'
import {
  DM_SUSPEND_REASON_CODE,
  NO_DELETE_NOTE,
  cancelDirect,
  checkCloseEligibility,
  deactivateDirect
} from '@/api/dm-admin'
import DmCloseSection from './DmCloseSection.vue'

/**
 * 停用 / 注销（需求 §7.1.4 + §5.5 作业链）。
 *
 * 按 **L3515「不可用即不显示」** 收敛：后端没有 dm/recover 与
 * dm/deactivate-readiness，所以「恢复」页签和"在途合单/未结退款"读取态已移除；
 * 组件文件 DmRecoverSection / DmDeactivateSection / DmDeactivateBlockers 保留，
 * 待后端补齐端点再接回。停用改为提交 `dm/status` 作业单（只开单，审批才改状态）。
 *
 * 注销两步：先调 `/v1/admin/dm/close?tenant_id&mch_no` 做前置校验（后端只校验不改状态），
 * 通过后再提交 `/v1/admin/dm/status` 的 CANCEL 作业单。仍要求渠道侧解约证明（前端必填，
 * 并入作业单 reason 说明；后端 OpenRequest 无该字段，不伪造）。
 * 另：**不提供删除入口**，原因见 NO_DELETE_NOTE，原文展示。
 */
const props = defineProps<{
  open: boolean
  mchNo: string
  tenantId: string
  mchName: string
  status: string
  canDeactivate: boolean
  canClose: boolean
}>()
const emit = defineEmits<{ close: []; changed: [notice: string] }>()

type Mode = 'deactivate' | 'close'

const mode = ref<Mode>('deactivate')
const busy = ref(false)
const actionError = ref('')
const notice = ref('')

const reason = ref('')
const proof = ref('')

const tabs = computed(() =>
  [
    { key: 'deactivate' as Mode, label: '停用', show: props.canDeactivate },
    { key: 'close' as Mode, label: '注销', show: props.canClose }
  ].filter((tab) => tab.show)
)

const reasonTooShort = computed(() => reason.value.trim().length < 5)

watch(
  () => [props.open, props.mchNo],
  () => {
    if (!props.open) return
    mode.value = 'deactivate'
    reason.value = ''
    proof.value = ''
    actionError.value = ''
    notice.value = ''
  },
  { immediate: true }
)

async function submitDeactivate(): Promise<void> {
  if (reasonTooShort.value) {
    actionError.value = '停用原因至少 5 个字：审批要据此判断是否合规处置，不能只写「停用」。'
    return
  }
  busy.value = true
  actionError.value = ''
  notice.value = ''
  try {
    // 字段逐一映射 DeactivationAdminController.OpenRequest，不用 mch_no/reason 简写。
    const result = await deactivateDirect(
      {
        subject_type: 'DM',
        deactivate_type: 'SUSPEND',
        tenant_id: props.tenantId,
        subject_no: props.mchNo,
        reason_code: DM_SUSPEND_REASON_CODE,
        reason: reason.value.trim()
      },
      createIdempotencyKey()
    )
    notice.value = result.note
    emit('changed', result.note)
  } catch (caught) {
    // 服务端拒绝时必须原样给出阻断项（如"合单能力仍开启"），不能只给"操作失败"。
    actionError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

async function submitClose(): Promise<void> {
  if (proof.value.trim() === '') {
    actionError.value =
      '注销必须回传渠道侧解约证明：平台只解除技术服务绑定与应用授权，渠道侧解约由商户自行办理。'
    return
  }
  busy.value = true
  actionError.value = ''
  notice.value = ''
  try {
    // 后端真实契约：/dm/close 是 query 两参的前置校验，不提交注销。
    await checkCloseEligibility(props.tenantId, props.mchNo, createIdempotencyKey())
    // 通过校验后提交 CANCEL 作业单；解约证明并入 reason（后端 OpenRequest 无该字段）。
    const result = await cancelDirect(
      {
        subject_type: 'DM',
        tenant_id: props.tenantId,
        subject_no: props.mchNo,
        reason_code: DM_SUSPEND_REASON_CODE,
        reason: `${reason.value.trim() || '商户申请注销'}；渠道侧解约证明：${proof.value.trim()}`
      },
      createIdempotencyKey()
    )
    notice.value = result.note
    emit('changed', result.note)
  } catch (caught) {
    actionError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <PayDrawer
    :open="open"
    title="停用 / 注销"
    :subtitle="`${mchName} · ${mchNo} · ${status}`"
    width="lg"
    @close="emit('close')"
  >
    <nav class="mode-tabs" aria-label="动作选择">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        type="button"
        class="mode-tabs__item"
        :class="{ 'is-active': mode === tab.key }"
        @click="mode = tab.key"
      >
        {{ tab.label }}
      </button>
    </nav>

    <template v-if="mode === 'deactivate'">
      <section class="precondition">
        <h3 class="precondition__title">停用前置（服务端会硬拦）</h3>
        <p>
          合单能力须先关闭，在途合单与未结退款须逐笔处理；只停主体不停合单会留下"停用但能分账"的裂缝。
          本端暂无前置读取入口，是否放行以服务端返回为准。
        </p>
      </section>

      <label class="field">
        <span>停用原因（至少 5 个字）</span>
        <textarea v-model="reason" placeholder="如：商户提交停用申请，配合合规检查" />
      </label>
      <p v-if="reasonTooShort && reason !== ''" class="page__info">
        还差 {{ 5 - reason.trim().length }} 个字。审批要据此判断是否合规处置。
      </p>

      <div v-if="canDeactivate" class="pane__actions">
        <button
          type="button"
          class="button is-danger"
          :disabled="busy || reasonTooShort"
          @click="submitDeactivate"
        >
          {{ busy ? '提交中' : '提交停用申请' }}
        </button>
      </div>
      <p class="note">
        提交后生成停用作业单（DRAFT），<strong>审批通过才改主体状态</strong>；停用后退款、对账、查询、结算四项仍可用。
      </p>
    </template>

    <template v-else-if="mode === 'close'">
      <DmCloseSection v-model:reason="reason" v-model:proof="proof" />
      <div v-if="canClose" class="pane__actions">
        <button
          type="button"
          class="button is-danger"
          :disabled="busy || proof.trim() === ''"
          @click="submitClose"
        >
          {{ busy ? '提交中' : '确认注销' }}
        </button>
      </div>
    </template>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <section class="no-delete">
      <h3 class="no-delete__title">为什么没有删除按钮</h3>
      <p class="no-delete__note">{{ NO_DELETE_NOTE }}</p>
    </section>

    <template #footer>
      <button type="button" class="button is-ghost" @click="emit('close')">关闭</button>
    </template>
  </PayDrawer>
</template>

<style scoped>
.mode-tabs {
  display: flex;
  gap: var(--space-1);
  margin-bottom: var(--space-3);
}

.mode-tabs__item {
  padding: 4px var(--space-3);
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--panel-2);
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  cursor: pointer;
}

.mode-tabs__item.is-active {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

.precondition {
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--panel-2);
  border-left: 3px solid var(--warn);
  border-radius: var(--radius-sm);
}

.precondition__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label-sm);
  letter-spacing: 0.06em;
}

.precondition p,
.note {
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}

.note strong {
  color: var(--warn);
}

.no-delete {
  padding: var(--space-3);
  margin-top: var(--space-3);
  background: var(--panel-3);
  border-radius: var(--radius-md);
}

.no-delete__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label-sm);
  letter-spacing: 0.06em;
}

.no-delete__note {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}
</style>
