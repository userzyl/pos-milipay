<script setup lang="ts">
import { computed } from 'vue'
import { formatDateTime } from '@pos-web/shared'
import type { IntegrationParam } from '@/api/integration'

/**
 * 接入参数键值区（需求 §4.10.1）。
 *
 * 只读呈现是关键设计：服务端恒回 `readonly: true`，页面不提供任何可直接编辑的字段。
 * 密钥与证书只回掩码——即使页面想显示明文，接口层也不返回。
 */
const props = defineProps<{ param: IntegrationParam }>()

const fields = computed<readonly { label: string; value: string; mono?: boolean }[]>(() => {
  const row = props.param
  return [
    { label: '号源', value: row.source_no, mono: true },
    { label: '服务商商户号', value: row.sp_mch_no, mono: true },
    { label: '密钥（掩码）', value: row.key_mask, mono: true },
    { label: '证书（掩码）', value: row.cert_mask, mono: true },
    { label: '证书到期日', value: formatDateTime(row.cert_expire_at) },
    { label: '回调地址', value: row.notify_url, mono: true },
    { label: '超时（毫秒）', value: String(row.timeout_ms) },
    { label: '重试次数', value: String(row.retry_times) },
    { label: '关单时限（分钟）', value: String(row.close_minutes) },
    { label: '参数版本', value: row.param_version, mono: true },
    { label: '最后修改人', value: row.last_modified_by },
    { label: '最后修改时间', value: formatDateTime(row.last_modified_at) }
  ]
})
</script>

<template>
  <dl class="param-list">
    <div v-for="item in fields" :key="item.label" class="param-list__item">
      <dt>{{ item.label }}</dt>
      <dd :class="{ mono: item.mono }">{{ item.value }}</dd>
    </div>
  </dl>
</template>

<style scoped>
.param-list {
  display: grid;
  gap: 0 var(--space-5);
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  margin: 0;
}

.param-list__item {
  display: grid;
  gap: var(--space-2);
  grid-template-columns: 110px minmax(0, 1fr);
  padding: var(--space-2) 0;
  border-bottom: 1px solid var(--border);
}

.param-list__item dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.param-list__item dd {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-body);
  word-break: break-all;
}

.mono {
  font-family: var(--font-mono);
  font-size: var(--text-label);
}
</style>
