<script setup lang="ts">
import { statusLabel } from '@pos-web/shared'
import { onMounted, ref } from 'vue'
import { PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import { fetchPartnerQualifications, type PartnerQualificationRow } from '@/api/partner-ext'

/**
 * P-SP-12 商户资质台账与到期预警（§6.12）：只看自家商户。
 * 到期前 30/15/7 天预警；过期只限制新增交易，退款/查询/对账/结算不受影响。
 */
const auth = session().auth
const canRead = auth.can('sp.qualification.read')
const rows = ref<PartnerQualificationRow[]>([])
const loading = ref(false)
const error = ref('')
const keyword = ref('')

function daysTo(validTo: string | null): number | null {
  if (!validTo) return null
  const target = Date.parse(validTo)
  if (Number.isNaN(target)) return null
  return Math.floor((target - Date.now()) / 86_400_000)
}

function hint(validTo: string | null): string {
  const days = daysTo(validTo)
  if (days === null) return '长期 / 未填'
  if (days < 0) return `已过期 ${-days} 天（限制新增交易）`
  if (days <= 7) return `距到期 ${days} 天（7 天预警）`
  if (days <= 15) return `距到期 ${days} 天（15 天预警）`
  if (days <= 30) return `距到期 ${days} 天（30 天预警）`
  return `距到期 ${days} 天`
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    rows.value = await fetchPartnerQualifications(
      keyword.value.trim() ? { mch_no: keyword.value.trim() } : {}
    )
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : '加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
})

/** 资质状态码 → 中文（未知码不直接外露）。 */
const QUAL_STATUS_LABEL: Readonly<Record<string, string>> = {
  VALID: '有效',
  EXPIRING: '即将到期',
  EXPIRED: '已过期',
  PENDING: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  ACTIVE: '有效',
  DISABLED: '已停用'
}
function qualStatusLabel(code: string): string {
  return QUAL_STATUS_LABEL[code] ?? '未知状态'
}
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">商户资质台账</h1>
      <p class="page__hint">
        到期前 30/15/7 天预警；证照过期只限制新增交易，退款、查询、对账、结算不受影响（§6.12）。
      </p>
    </header>

    <PayPageState v-if="!canRead" state="forbidden" description="当前账号没有查看商户资质的权限。" />
    <PayPageState v-else-if="loading" state="loading" />
    <PayPageState v-else-if="error" state="error" :description="error" @retry="load" />

    <template v-else>
      <form class="toolbar" @submit.prevent="load">
        <input v-model="keyword" placeholder="按商户号查询（留空看全部）" />
        <button type="submit">查询</button>
      </form>

      <PayPageState v-if="rows.length === 0" state="empty" description="名下商户暂无资质记录。" />
      <table v-else class="table">
        <thead>
          <tr><th>商户</th><th>资质类型</th><th>证件名称</th><th>证号（脱敏）</th><th>有效期</th><th>状态</th></tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.qual_no">
            <td>{{ row.mch_name || row.mch_no }}</td>
            <td>{{ statusLabel('qualificationType', row.qual_type) }}</td>
            <td>{{ row.qual_name }}</td>
            <td class="mono">{{ row.cert_no }}</td>
            <td>{{ row.valid_to ?? '—' }}<br /><small>{{ hint(row.valid_to) }}</small></td>
            <td>{{ qualStatusLabel(row.status) }}</td>
          </tr>
        </tbody>
      </table>
    </template>
  </section>
</template>

<style scoped>
.toolbar { display: flex; gap: 8px; margin-bottom: 14px; }
.toolbar input { padding: 6px 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); }
.toolbar button { padding: 4px 12px; cursor: pointer; }
.table { width: 100%; border-collapse: collapse; font-size: var(--text-body); }
.table th, .table td { padding: 8px 10px; text-align: left; border-bottom: 1px solid var(--border); }
.table th { color: var(--ink-3); font-weight: 500; }
.mono { font-family: var(--font-mono); }
small { color: var(--warn); }
</style>
