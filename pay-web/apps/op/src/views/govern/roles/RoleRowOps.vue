<script setup lang="ts">
import { computed } from 'vue'
import type { RoleRow } from '@/api/approval-execute'
import { roleOpsNotice } from './use-role-actions'

/**
 * 角色行内信息区：**无编辑、删除按钮**（需求 §3.11、§15.1）。
 *
 * 后端实测只有角色查询，没有写接口。此前"内置角色不渲染编辑/删除"是业务约束，
 * 现在所有角色都不可写，是能力缺口；两者都要说明，不能只把按钮藏掉让人猜。
 */
const props = defineProps<{ record: RoleRow }>()

const notice = computed(() => roleOpsNotice(props.record))

const SCOPE_LABEL: Readonly<Record<string, string>> = {
  PLATFORM: '平台',
  SERVICE_PROVIDER: '服务商',
  MERCHANT: '商户',
  DIRECT_MERCHANT: '直连商户'
}

const scopeLabel = computed(() => SCOPE_LABEL[props.record.data_scope] ?? props.record.data_scope)
</script>

<template>
  <div class="role-ops">
    <p class="role-ops__note" :class="{ 'is-locked': record.builtin }">
      <span aria-hidden="true">{{ record.builtin ? '锁' : '只' }}</span>
      {{ notice }}
    </p>

    <span class="role-ops__meta">
      {{ scopeLabel }} · 权限点 {{ record.permission_count }} 项 · 在用账号
      {{ record.account_count }} 个
    </span>
  </div>
</template>

<style scoped>
.role-ops {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.role-ops__note {
  display: flex;
  gap: 6px;
  align-items: flex-start;
  margin: 0;
  color: var(--ink-3);
  font-size: 11px;
  line-height: 1.55;
}

.role-ops__note.is-locked {
  color: var(--ink-3);
}

.role-ops__note span {
  flex: 0 0 auto;
  padding: 0 4px;
  color: var(--ink-4);
  font-size: 10px;
  background: var(--panel-3);
  border-radius: var(--radius-xs);
}

.role-ops__meta {
  color: var(--ink-4);
  font-size: 11px;
}
</style>
