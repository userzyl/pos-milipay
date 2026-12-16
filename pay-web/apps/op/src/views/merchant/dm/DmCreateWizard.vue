<script setup lang="ts">
import { ref, watch } from 'vue'
import { PayDrawer } from '@pos-web/ui'
import DmStepArchive from './DmStepArchive.vue'

/**
 * 直连商户建档抽屉（需求 §7.1.1）。
 *
 * 原五步向导（建档 → 渠道签约 → 独立结算 → 能力开通 → 账号初始化）已按
 * **L3515「不可用即不显示」收敛**：后端实测只有 `/v1/admin/dm/create`，
 * 没有 dm/sign、dm/settle-config、dm/capability、dm/init-admin 端点。
 * 保留一个会调用不存在端点的步骤，等于给运营一个"点了必然失败"的入口。
 *
 * 组件文件（DmStepRail / DmStepSign / DmStepSettle / DmStepCapability /
 * DmStepAdmin）保留，待后端补齐端点后再接回；本抽屉不再渲染它们。
 * 建档结果只展示服务端返回的 status 与 next_step，不自造"已开通"。
 */
const props = defineProps<{
  open: boolean
  /** 建档权限；无权限时整块「建档」入口不出现（H4）。 */
  canCreate: boolean
}>()

const emit = defineEmits<{
  close: []
  created: [mchNo: string]
}>()

const mchNo = ref('')
const archiveStatus = ref('')
const archiveNextStep = ref('')

function onArchiveDone(payload: {
  mchNo: string
  contactMobile: string
  settleAccountMask: string
  status: string
  nextStep: string
}): void {
  mchNo.value = payload.mchNo
  archiveStatus.value = payload.status
  archiveNextStep.value = payload.nextStep
  emit('created', payload.mchNo)
}

function close(): void {
  emit('close')
}

/** 关闭后重开必须回到干净状态：抽屉关闭时组件实例不销毁，会残留上一次的商户号。 */
watch(
  () => props.open,
  (open) => {
    if (open) return
    mchNo.value = ''
    archiveStatus.value = ''
    archiveNextStep.value = ''
  }
)
</script>

<template>
  <PayDrawer
    :open="open"
    title="直连商户建档"
    subtitle="平台代建直连商户档案；结果以服务端返回为准，前端不宣称后续步骤已成功"
    width="lg"
    @close="close"
  >
    <DmStepArchive v-if="canCreate" @done="onArchiveDone" />

    <p v-if="archiveStatus" class="page__info" role="status">
      建档结果：商户号 {{ mchNo }}，状态
      <strong>{{ archiveStatus === 'PENDING_SIGN' ? '待签约' : archiveStatus ? '已受理' : '—' }}</strong
      >。{{ archiveNextStep }}
      <span class="wizard-note">建档完成<strong>不等于已开通</strong>，此时商户可登录但不能下单。</span>
    </p>

    <template #footer>
      <button type="button" class="button is-ghost" @click="close">关闭</button>
    </template>
  </PayDrawer>
</template>

<style scoped>
.wizard-note {
  display: block;
  margin-top: 4px;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
