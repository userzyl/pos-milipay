<script setup lang="ts">
import { computed } from 'vue'

/**
 * 空态线稿（二期基座）。
 *
 * 存在的理由：纯文字空态在四端四十多页里长得一样，读者分不清"没数据"和"没做完"。
 * 全部 SVG 手绘、只用 currentColor 与 accent-soft，不带位图、不带 emoji。
 */
const props = withDefaults(
  defineProps<{
    variant?: 'empty' | 'search' | 'error'
    size?: number
  }>(),
  {
    variant: 'empty',
    size: 96
  }
)

const boxHeight = computed(() => Math.round(props.size * 0.72))
</script>

<template>
  <svg
    class="pay-empty-art"
    :class="`is-${variant}`"
    :width="size"
    :height="boxHeight"
    viewBox="0 0 96 69"
    role="presentation"
    aria-hidden="true"
  >
    <g fill="none" stroke="currentColor" stroke-linecap="round" stroke-width="1.2">
      <path class="pay-empty-art__frame" d="M8 60h80" />
      <path class="pay-empty-art__sheet" d="M22 52V14h34l14 14v24z" />
      <path class="pay-empty-art__fold" d="M56 14v14h14" />
      <path class="pay-empty-art__line" d="M30 30h18M30 38h26M30 46h12" />
      <g v-if="variant === 'search'">
        <circle class="pay-empty-art__lens" cx="66" cy="44" r="8.5" />
        <path class="pay-empty-art__lens" d="M72 50l6 6" />
      </g>
      <g v-else-if="variant === 'error'">
        <path class="pay-empty-art__mark" d="M66 40v10" />
        <circle class="pay-empty-art__mark" cx="66" cy="56" r="0.9" fill="currentColor" />
      </g>
      <g v-else>
        <path class="pay-empty-art__spark" d="M66 34v10M61 39h10" />
      </g>
    </g>
  </svg>
</template>

<style scoped>
.pay-empty-art {
  display: block;
  margin: 0 auto 10px;
  color: var(--ink-3);
  opacity: 0.85;
}

.pay-empty-art.is-error {
  color: var(--down);
}

.pay-empty-art__sheet {
  fill: var(--accent-soft);
  opacity: 0.5;
}

.pay-empty-art__fold {
  fill: var(--bg);
}

.pay-empty-art__line {
  stroke: var(--border-strong);
}

.pay-empty-art__frame {
  stroke: var(--border-strong);
}
</style>
