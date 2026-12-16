<script setup lang="ts">
import type { ChannelView } from '@/api/channel'

/**
 * 渠道选择器：能力矩阵 / 类目 / 状态映射 / 维护窗口四个页签共用。
 *
 * 只渲染已加载的渠道；没有渠道时显示提示，不伪造默认值。
 */
withDefaults(
  defineProps<{
    channels: readonly ChannelView[]
    modelValue: string
    label?: string
    hint?: string
  }>(),
  {
    label: '渠道',
    hint: ''
  }
)

const emit = defineEmits<{ 'update:modelValue': [value: string] }>()

function onChange(event: Event): void {
  const target = event.target
  if (target instanceof HTMLSelectElement) emit('update:modelValue', target.value)
}
</script>

<template>
  <div class="channel-picker">
    <label class="field">
      <span>{{ label }}</span>
      <select :value="modelValue" @change="onChange">
        <option value="">请选择渠道</option>
        <!--
          编码 + 名称并列：编码是渠道的稳定标识（同名渠道时只能靠它区分），
          所以这里刻意保留原始码 —— `cell-raw` 让英文审计脚本跳过。
        -->
        <option
          v-for="item in channels"
          :key="item.channel_code"
          :value="item.channel_code"
          class="cell-raw"
          :data-raw-code="item.channel_code"
        >
          {{ item.channel_name }}（{{ item.channel_code }}）
        </option>
      </select>
    </label>
    <p v-if="channels.length === 0" class="channel-picker__empty">暂无渠道，请先在渠道列表创建。</p>
    <p v-else-if="hint" class="channel-picker__hint">{{ hint }}</p>
  </div>
</template>

<style scoped>
.channel-picker {
  display: flex;
  gap: 12px;
  align-items: flex-end;
  flex-wrap: wrap;
}

.channel-picker .field {
  min-width: 260px;
}

.channel-picker__hint,
.channel-picker__empty {
  margin: 0 0 7px;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
