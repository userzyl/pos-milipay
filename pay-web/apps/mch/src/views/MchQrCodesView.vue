<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { PAY_EMPTY_SCENE_DEFAULT_LIST, PayDataTable, PayPageState, PayStatStrip, PayStatusTag, type PayStatItem, type PayTableColumn } from '@pos-web/ui'
import {
  QR_AMOUNT_MODE_TEXT,
  QR_TYPE_TEXT,
  fetchMchQrCodes,
  runSelfCheck,
  type MchQrCode,
  type SelfCheckResult
} from '@/api/qrcode'
import { session } from '@/stores/instance'
import QrPreviewPanel from './QrPreviewPanel.vue'

/**
 * P-MC-13 收款码（需求 §4、§18.1）。
 *
 * 三条责任边界：
 * 1. 只读列表：收款码是"扫码入口"，编号进过顾客的手机，不能在本页改或删；
 * 2. 收款测试（接入自检）是本页的核心动作——商户上线第一件事就是"确认我能不能收到钱"，
 *    没有自检就要走完整客诉流程；
 * 3. 金额模式不可混用：固定码让顾客输金额，终端码由收银员输，两者的失败原因完全不同。
 */
const auth = session().auth
const canRead = auth.can('mch.qr.read')
const canSelfCheck = auth.can('mch.app.read')

const rows = ref<readonly MchQrCode[]>([])
const loading = ref(false)
const error = ref('')
const selecting = ref<MchQrCode | null>(null)

const checking = ref(false)
const checkResult = ref<SelfCheckResult | null>(null)
const checkError = ref('')

const columns: readonly PayTableColumn[] = [
  { key: 'qr_no', title: '收款码编号', dataIndex: 'qr_no', width: 220 },
  { key: 'qr_type', title: '类型', dataIndex: 'qr_type', width: 120 },
  { key: 'store_name', title: '门店', dataIndex: 'store_name', width: 140 },
  { key: 'terminal_no', title: '终端', dataIndex: 'terminal_no', width: 100 },
  { key: 'amount_mode', title: '金额方式', dataIndex: 'amount_mode', width: 130 },
  { key: 'scan_count_30d', title: '近 30 天扫码', dataIndex: 'scan_count_30d', width: 120, align: 'right' },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 120 }
]

const tableState = computed(() => {
  if (!canRead) return 'forbidden' as const
  if (loading.value) return 'loading' as const
  if (error.value) return 'error' as const
  return rows.value.length === 0 ? ('empty' as const) : ('ready' as const)
})

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const active = all.filter((row) => row.status === 'ACTIVE').length
  const scans = all.reduce((sum, row) => sum + row.scan_count_30d, 0)
  return [
    { label: '收款码总数', value: String(all.length), unit: '个' },
    { label: '启用中', value: String(active), unit: '个', tone: 'up' },
    { label: '近 30 天扫码', value: scans.toLocaleString('zh-CN'), unit: '次', hint: '含重复扫码' }
  ]
})

function toCode(record: Record<string, unknown>): MchQrCode {
  return record as unknown as MchQrCode
}

function typeLabel(code: string): string {
  return QR_TYPE_TEXT[code]?.label ?? code
}

function modeLabel(code: string): string {
  return QR_AMOUNT_MODE_TEXT[code] ?? code
}

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    rows.value = await fetchMchQrCodes()
  } catch (caught) {
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

async function selfCheck(): Promise<void> {
  if (!canSelfCheck) return
  checking.value = true
  checkError.value = ''
  checkResult.value = null
  try {
    checkResult.value = await runSelfCheck()
  } catch (caught) {
    checkError.value = errorOf(caught)
  } finally {
    checking.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">收款码</h1>
        <p class="page__hint">
          顾客扫的就是这些码。编号进过顾客手机，因此只能新建、不能改；先做收款测试再贴码。
        </p>
      </div>
      <button
        v-if="canSelfCheck"
        type="button"
        class="page__primary"
        :disabled="checking"
        @click="selfCheck"
      >
        {{ checking ? '检测中…' : '收款测试' }}
      </button>
    </header>

    <PayStatStrip v-if="canRead" :items="stats" label="收款码概览" />

    <section v-if="checkResult" class="check" :class="{ 'is-fail': !checkResult.passed }">
      <header class="check__head">
        <strong>{{ checkResult.passed ? '收款测试通过，可以开始收款' : '收款测试未通过' }}</strong>
        <span class="check__meta">检测时间 {{ checkResult.checked_at }}</span>
      </header>
      <ul class="check__items">
        <li v-for="item in checkResult.items" :key="item.key" class="check__item">
          <PayStatusTag :code="item.passed ? 'SUCCESS' : 'FAILED'" kind="payment" />
          <span class="check__label">{{ item.label }}</span>
          <span class="check__detail">{{ item.detail }}</span>
          <span v-if="item.next_step" class="check__next">下一步：{{ item.next_step }}</span>
        </li>
      </ul>
      <p class="check__rid">本次检测 request_id：{{ checkResult.request_id }}</p>
    </section>

    <p v-if="checkError" class="page__error" role="alert">{{ checkError }}</p>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="qr_no"
      :total="rows.length"
      :state="tableState"
      :error-text="error"
      :empty-scene="PAY_EMPTY_SCENE_DEFAULT_LIST"
      empty-text="当前商户还没有生成收款码。门店审核通过后，系统会自动生成门店固定码；如需终端码，请先在「终端状态」绑定终端。"
      @retry="load"
    >
      <template #bodyCell="{ column, text }">
        <template v-if="column.key === 'qr_type'">
          <span class="type">{{ typeLabel(String(text)) }}</span>
        </template>
        <template v-else-if="column.key === 'amount_mode'">
          {{ modeLabel(String(text)) }}
        </template>
        <template v-else-if="column.key === 'status'">
          <PayStatusTag :code="String(text)" kind="qrcode" />
        </template>
        <template v-else>{{ text }}</template>
      </template>
      <template #actions="{ record }">
        <button type="button" class="link" @click="selecting = toCode(record)">查看码</button>
      </template>
    </PayDataTable>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有查看收款码的权限，因此这里不显示任何收款码。这不是没有码，请让商户管理员为你开通「收款码查看」权限。"
    />

    <QrPreviewPanel :code="selecting" @close="selecting = null" />
  </section>
</template>

<style scoped>
.page__primary {
  flex: 0 0 auto;
  height: 34px;
  padding: 0 18px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.page__primary:disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.check {
  padding: 14px 16px;
  margin-bottom: 14px;
  background: var(--bg);
  border: 1px solid var(--up-border);
  border-left: 3px solid var(--up);
  border-radius: var(--radius-md);
}

.check.is-fail {
  border-color: var(--down-border);
  border-left-color: var(--down);
}

.check__head {
  display: flex;
  gap: 12px;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 10px;
  color: var(--ink-1);
  font-size: var(--text-section);
}

.check__meta {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.check__items {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.check__item {
  display: grid;
  grid-template-columns: 72px 140px 1fr;
  gap: 10px;
  align-items: baseline;
  padding: 6px 0;
  border-top: 1px solid var(--border);
}

.check__label {
  color: var(--ink-1);
  font-size: var(--text-body);
}

.check__detail {
  color: var(--ink-2);
  font-size: var(--text-body);
}

.check__next {
  grid-column: 2 / -1;
  color: var(--warn);
  font-size: var(--text-label);
}

.check__rid {
  margin: 10px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  font-family: var(--font-mono);
}

.mono {
  font-family: var(--font-mono);
}

.hint {
  display: block;
  color: var(--ink-3);
  font-size: 11px;
}

.link {
  padding: 0;
  color: var(--accent);
  font-size: var(--text-body);
  background: none;
  border: 0;
  cursor: pointer;
}

.link:hover {
  text-decoration: underline;
}
</style>
