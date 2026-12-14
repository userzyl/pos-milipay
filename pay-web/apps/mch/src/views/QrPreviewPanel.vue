<script setup lang="ts">
import { computed } from 'vue'
import { PayDetailPanel, PayDrawer, type PayDetailItem } from '@pos-web/ui'
import { QR_AMOUNT_MODE_TEXT, QR_TYPE_TEXT, type MchQrCode } from '@/api/qrcode'

/**
 * 收款码预览（P-MC-13 的详情抽屉）。
 *
 * 为什么用抽屉而不是新页面：查码不产生独立任务上下文，关掉即弃（IA §0.1）。
 * 这里**不渲染真实二维码图像**——码图由服务端按 `qr_no` 生成，前端只给编号与用途，
 * 避免"前端自造二维码内容"导致扫出来的链接与服务端不一致。
 */
const props = defineProps<{ code: MchQrCode | null }>()

const emit = defineEmits<{ close: [] }>()

const items = computed<readonly PayDetailItem[]>(() => {
  const code = props.code
  if (!code) return []
  const typeMeta = QR_TYPE_TEXT[code.qr_type]
  return [
    { label: '收款码编号', value: code.qr_no },
    { label: '类型', value: typeMeta?.label ?? code.qr_type },
    { label: '用途', value: typeMeta?.hint ?? '—' },
    { label: '门店', value: code.store_name },
    { label: '终端', value: code.terminal_no ?? '门店固定码，不绑终端' },
    { label: '金额方式', value: QR_AMOUNT_MODE_TEXT[code.amount_mode] ?? code.amount_mode },
    { label: '近 30 天扫码', value: `${code.scan_count_30d} 次` },
    { label: '创建时间', value: code.created_at }
  ]
})
</script>

<template>
  <PayDrawer :open="code !== null" title="收款码详情" subtitle="编号不可修改" @close="emit('close')">
    <div v-if="code" class="qr">
      <div class="qr__plate">
        <span class="qr__mark" aria-hidden="true">QR</span>
        <strong class="qr__no">{{ code.qr_no }}</strong>
        <span class="qr__store">{{ code.store_name }}</span>
      </div>
      <p class="qr__note">
        码图由服务端按编号生成。打印或贴码前请先用「收款测试」确认能收到钱；
        编号进入过顾客手机，如需更换只能新建，不能修改编号。
      </p>
      <PayDetailPanel title="收款码信息" :items="items" />
    </div>
  </PayDrawer>
</template>

<style scoped>
.qr {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.qr__plate {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: center;
  padding: 24px 16px;
  background:
    radial-gradient(120% 120% at 50% 0%, var(--accent-soft), transparent 68%),
    var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.qr__mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  color: var(--on-accent);
  font-weight: 700;
  font-size: 16px;
  background: var(--accent);
  border-radius: var(--radius-md);
}

.qr__no {
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-section);
  font-family: var(--font-mono);
}

.qr__store {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.qr__note {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
