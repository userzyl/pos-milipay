<script setup lang="ts">
/**
 * 详情分区容器（规范 §6.2、§4.1 档 C）。
 *
 * 用于「全页详情」：多分区 + 右侧 sticky 锚点导航。
 * 与 `PayDetailPanel`（键值面板）的分工：
 *   - `PayDetailPanel`：≤20 个只读字段的"快看"（抽屉里用）；
 *   - 本组件：≥4 个分区、需要"一屏回答"的"深做"（全页详情用）。
 *
 * 设计约束（来自诊断 §2.3）：详情页若只剩两三个字段，底部会留大片空白，
 * 所以分区之间用 20px 节奏堆叠，并允许末分区放"变更历史"填满。
 */
export interface DetailSection {
  readonly key: string
  readonly title: string
  /** 一句话说明这个分区回答什么问题。 */
  readonly hint?: string
  /** 分区内的关联实体跳转（最多 2 个直接可见）。 */
  readonly links?: readonly { readonly label: string; readonly path: string }[]
}

withDefaults(
  defineProps<{
    sections: readonly DetailSection[]
    activeKey?: string
    /** 关闭锚点导航（窄屏自动关闭）。 */
    hideAnchor?: boolean
  }>(),
  {
    activeKey: '',
    hideAnchor: false
  }
)

const emit = defineEmits<{
  'select-section': [key: string]
  follow: [path: string]
}>()
</script>

<template>
  <div class="detail-panel" :class="{ 'no-anchor': hideAnchor }">
    <nav v-if="!hideAnchor" class="detail-panel__anchor" aria-label="详情分区导航">
      <p class="detail-panel__anchor-title">分区</p>
      <button
        v-for="section in sections"
        :key="section.key"
        type="button"
        class="detail-panel__anchor-item"
        :class="{ 'is-active': section.key === activeKey }"
        @click="emit('select-section', section.key)"
      >
        {{ section.title }}
      </button>
    </nav>

    <div class="detail-panel__sections">
      <section
        v-for="section in sections"
        :id="`section-${section.key}`"
        :key="section.key"
        class="detail-panel__section"
      >
        <header class="detail-panel__section-head">
          <h2 class="detail-panel__section-title">{{ section.title }}</h2>
          <div v-if="section.links?.length" class="detail-panel__links">
            <a
              v-for="link in section.links.slice(0, 2)"
              :key="link.path"
              class="detail-panel__link"
              :href="link.path"
              @click.prevent="emit('follow', link.path)"
            >
              {{ link.label }} →
            </a>
          </div>
        </header>
        <p v-if="section.hint" class="detail-panel__section-hint">{{ section.hint }}</p>
        <div class="detail-panel__section-body">
          <slot :name="section.key" :section="section" />
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
/* 左内容 2/3 + 右锚点 1/3 的经典详情布局；窄屏锚点隐藏（滚动即可） */
.detail-panel {
  display: grid;
  gap: var(--space-5);
  grid-template-columns: minmax(0, 1fr) 180px;
  align-items: start;
}

.detail-panel.no-anchor {
  grid-template-columns: minmax(0, 1fr);
}

.detail-panel__anchor {
  position: sticky;
  top: var(--space-4);
  display: flex;
  flex-direction: column;
  gap: 2px;
  order: 2;
  padding: var(--space-3);
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}

.detail-panel__anchor-title {
  margin: 0 0 var(--space-2);
  padding: 0 8px;
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-micro);
  letter-spacing: 0.08em;
}

.detail-panel__anchor-item {
  padding: 6px 8px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label-sm);
  text-align: left;
  background: transparent;
  border: 0;
  border-left: 2px solid transparent;
  border-radius: 0 var(--radius-xs) var(--radius-xs) 0;
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.detail-panel__anchor-item:hover {
  color: var(--ink-1);
  background: var(--surface-2);
}

.detail-panel__anchor-item.is-active {
  color: var(--accent);
  font-weight: var(--weight-semibold);
  background: var(--accent-soft);
  border-left-color: var(--accent);
}

.detail-panel__sections {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
  order: 1;
  min-width: 0;
}

/* 分区卡：L1 + 1px 细线 + shadow-1；与表格同族但权重更低（无 sticky 表头） */
.detail-panel__section {
  padding: var(--space-4) var(--space-5) var(--space-5);
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

.detail-panel__section-head {
  display: flex;
  gap: var(--space-3);
  align-items: baseline;
  justify-content: space-between;
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--border-soft);
}

.detail-panel__section-title {
  margin: 0;
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-section);
  letter-spacing: var(--tracking-tight);
}

.detail-panel__links {
  display: flex;
  gap: var(--space-3);
}

.detail-panel__link {
  color: var(--accent);
  font-size: var(--text-label-sm);
  text-decoration: none;
  white-space: nowrap;
}

.detail-panel__link:hover {
  text-decoration: underline;
}

.detail-panel__section-hint {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.detail-panel__section-body {
  margin-top: var(--space-3);
}

@media (width <= 900px) {
  .detail-panel {
    grid-template-columns: minmax(0, 1fr);
  }

  .detail-panel__anchor {
    display: none;
  }
}
</style>
