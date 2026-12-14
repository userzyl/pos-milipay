<script setup lang="ts">
import { computed } from 'vue'
import { resolveStatus, type StatusKind } from '@pos-web/shared'

/**
 * 状态标签（F12 §3.4、§5.2）。
 *
 * 颜色与文字双通道；未知状态原样显示码值，绝不显示"失败"。
 * 视觉：软底胶囊，不用描边堆色——描边彩色标签是廉价后台的典型体征。
 */
const props = defineProps<{
  kind: StatusKind
  code: string
}>()

const view = computed(() => resolveStatus(props.kind, props.code))
</script>

<template>
  <span
    class="pay-status-tag"
    :class="`is-${view.tone}`"
    :data-code="view.code"
    :data-tone="view.tone"
  >
    {{ view.label }}
  </span>
</template>

<style scoped>
.pay-status-tag {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  padding: 0 9px;
  color: var(--ink-3);
  font-weight: 600;
  font-size: var(--text-label);
  line-height: 22px;
  white-space: nowrap;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
  box-shadow: inset 0 1px 0 var(--glass-border);
}

.pay-status-tag::before {
  width: 5px;
  height: 5px;
  content: '';
  background: currentcolor;
  border-radius: 50%;
  opacity: 0.9;
}

.pay-status-tag.is-success {
  color: var(--up);
  background: var(--up-soft);
  border-color: var(--up-border);
}

.pay-status-tag.is-processing {
  color: var(--info);
  background: var(--info-soft);
  border-color: var(--info-border);
}

.pay-status-tag.is-warning {
  color: var(--warn);
  background: var(--warn-soft);
  border-color: var(--warn-border);
}

.pay-status-tag.is-error {
  color: var(--down);
  background: var(--down-soft);
  border-color: var(--down-border);
}

.pay-status-tag.is-default {
  color: var(--ink-3);
  background: var(--panel-2);
}
</style>
