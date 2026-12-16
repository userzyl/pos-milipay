<script setup lang="ts">
import { computed } from 'vue'
import { resolveDict, type DictKind } from '@pos-web/shared'

/**
 * 字典文本：把一个业务码渲染成中文。
 *
 * ## 为什么要有这个组件（而不是每处写 `resolveDict(...).label`）
 *
 * 上一轮"英文清零"翻车的根因不是字典缺项，而是**页面仍在裸渲染 `record.status`**。
 * 只要渲染路径上没有强制经过字典，就一定会漏 —— 52 个页面、上百个字段，
 * 靠人逐处检查必然有遗漏。
 *
 * 这个组件的作用是**把"查字典"变成一个不可绕过的渲染动作**：
 * 页面里要显示业务码，就写 `<DictText kind="channelType" :code="row.channel_type" />`。
 * 它同时承担三件事：
 *   1. 命中字典 → 中文
 *   2. 未命中 → 原样 + `data-raw` 标记（可被审计脚本识别，也能在样式上区分）
 *   3. 空值 → `—`（不出现 undefined）
 *
 * ## 什么时候**不该**用它
 *
 * 编号类字段（`M202600001`、`SP20260001`、`T-01`、`-Z001`）和协议名
 * （`WXPAY` 作为渠道代码前缀、`CNY`、`MCC`、`SLA`）不该翻译 ——
 * 它们是排障时的定位键，翻译后反而失去追溯价值。这类字段直接用文本渲染，
 * 并加 `cell-raw` 类让审计脚本跳过。
 */
const props = defineProps<{
  /** 字典类别。写错会在编译期报错（`DictKind` 是字面量联合）。 */
  kind: DictKind
  /** 业务码。允许 undefined/null —— 会渲染成 `—`。 */
  code: string | number | null | undefined
  /** 未命中字典时是否隐藏原始码（默认显示，便于发现漏配）。 */
  hideRaw?: boolean
}>()

const view = computed(() => resolveDict(props.kind, props.code == null ? '' : String(props.code)))
</script>

<template>
  <!--
    未命中字典时用 `is-raw` 中性样式 + 虚线点 + title 露出原码：
    既让运营一眼看出"这是后端给了个没配的码"，也让审计脚本能定位。
  -->
  <span
    v-if="view.raw && !hideRaw"
    class="dict-text is-raw"
    :data-raw-dict="kind"
    :data-raw-code="view.code"
    :title="`字典 ${kind} 未配置该码：${view.code}`"
  >
    {{ view.code }}
  </span>
  <span v-else :class="{ 'dict-text': true, 'is-raw': view.raw }">{{ view.label }}</span>
</template>

<style scoped>
.dict-text {
  white-space: nowrap;
}

/*
 * 原始码兜底样式：中性灰 + 等宽 + 虚线下划线。
 * 不用红色 —— 未配码不是错误，只是"尚未中文命名"，用错误色会引发误报。
 */
.dict-text.is-raw {
  padding: 0 4px;
  color: var(--ink-3);
  font-family: var(--font-mono, ui-monospace, monospace);
  font-size: 0.92em;
  background: var(--surface-2);
  border-bottom: 1px dashed var(--ink-4);
  border-radius: 3px;
}
</style>
