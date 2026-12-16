<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { formatDate } from '@pos-web/shared'
import { PayDataTable, PayPageState, type PayTableColumn } from '@pos-web/ui'
import { fetchDmChannelSigns, type DmChannelSign } from '@/api/dm'
import { session } from '@/stores/instance'

/**
 * P-DM-06 渠道签约关系（需求 §7）。
 *
 * 直连端的核心差异：**持自有商户号，不经服务商与号源**。
 * 因此这一页展示的是"渠道侧我家自己的签约主体"，不是"我被分配了什么"。
 */
const auth = session().auth
const canRead = auth.can('dm.profile.read')

const rows = ref<readonly DmChannelSign[]>([])
const loading = ref(false)
const error = ref('')

const columns: readonly PayTableColumn[] = [
  { key: 'channel_name', title: '渠道', dataIndex: 'channel_name', width: 130 },
  { key: 'own_merchant_no', title: '自有商户号', dataIndex: 'own_merchant_no', width: 200 },
  { key: 'protocol_version', title: '协议版本', dataIndex: 'protocol_version', width: 130 },
  { key: 'sign_status', title: '签约状态', dataIndex: 'sign_status', width: 120 },
  { key: 'signed_at', title: '签约时间', dataIndex: 'signed_at', width: 120 },
  { key: 'expire_at', title: '协议到期', dataIndex: 'expire_at', width: 120 },
  { key: 'app_id', title: '渠道侧 AppID', dataIndex: 'app_id', width: 200 }
]

const state = computed(() => {
  if (!canRead) return 'forbidden' as const
  if (loading.value) return 'loading' as const
  if (error.value) return 'error' as const
  return rows.value.length === 0 ? ('empty' as const) : ('ready' as const)
})

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '加载失败，请稍后重试'
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    const data = await fetchDmChannelSigns()
    rows.value = data.signs
  } catch (caught) {
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">渠道签约关系</h1>
      <p class="page__hint">
        直连商户持有自有商户号，不经服务商与号源。未完成签约的渠道无法收单，合单能力也要求全部渠道已签约。
      </p>
    </header>

    <PayDataTable
      :columns="columns"
      :rows="rows"
      row-key="channel_code"
      :total="rows.length"
      :state="state"
      :error-text="error"
      empty-text="还没有任何渠道签约记录。直连商户建档后需与渠道侧单独签约，签约完成前不能收单。"
      @retry="load"
    >
      <template #bodyCell="{ column, text }">
        <template v-if="column.key === 'sign_status'">
          <span class="sign" :class="text === 'SIGNED' ? 'is-ok' : 'is-pending'">
            {{ text === 'SIGNED' ? '已签约' : text === 'NOT_SIGNED' ? '未签约' : '未知状态' }}
          </span>
        </template>
        <template v-else-if="column.key === 'signed_at' || column.key === 'expire_at'">
          {{ text ? formatDate(String(text)) : '—' }}
        </template>
        <template v-else-if="column.key === 'own_merchant_no' || column.key === 'app_id'">
          <span class="mono">{{ text ?? '—' }}</span>
        </template>
        <template v-else>{{ text || '—' }}</template>
      </template>
    </PayDataTable>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有查看渠道签约的权限，所以这里不显示任何签约关系。这不是没有签约，请联系直连管理员开通权限。"
    />
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 14px;
}

.page__title {
  margin: 0 0 4px;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-title);
}

.page__hint {
  max-width: 74ch;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-body);
  line-height: 1.7;
}

.sign {
  font-size: var(--text-body);
}

.sign.is-ok {
  color: var(--up);
}

.sign.is-pending {
  color: var(--warn);
  font-weight: 600;
}

.mono {
  font-family: var(--font-mono);
}
</style>
