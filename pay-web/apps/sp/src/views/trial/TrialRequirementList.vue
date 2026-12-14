<script setup lang="ts">
import { computed } from 'vue'
import { canConvertToPaid, convertGaps, type TrialStatus } from '@/api/partner-onboard'

/**
 * 转正四项进度（需求 §5.1.1「试用期能否转正式号源」）。
 *
 * 四项**缺一不可**，且必须**逐条列出**而不是"材料未齐"。理由与 A 路径的前置三件同源：
 * 服务商要知道去补哪一份；合并成一句话会让它反复来问，也让"还差什么"变成猜谜。
 *
 * 每项都带一句"为什么需要它"——四项里最容易被认为是冗余的是「费率确认书」，
 * 不写清"缺它则无计费依据"，它就会被当成重复用印而拖着不签。
 */
const props = defineProps<{ status: TrialStatus }>()

const passed = computed(() => canConvertToPaid(props.status.convert_requirements))
const gaps = computed(() => convertGaps(props.status.convert_requirements))
const doneCount = computed(() => 4 - gaps.value.length)

const ITEMS = [
  { key: 'contract' as const, label: '合同已生效', hint: '服务商合作协议电子签署并生效' },
  {
    key: 'rate_confirm' as const,
    label: '费率确认书已生效',
    hint: '与主合同分开签署；缺它则无计费依据'
  },
  {
    key: 'deposit_rule' as const,
    label: '保证金规则已配置',
    hint: '实缴 ≥ 应缴才允许新增商户；缺它则欠缴风险无兜底'
  },
  {
    key: 'kyc_passed' as const,
    label: '主体尽调已通过',
    hint: '受益所有人、制裁/PEP、类目匹配、风险初评四项'
  }
]

const view = computed(() =>
  ITEMS.map((item) => ({ ...item, done: props.status.convert_requirements[item.key] }))
)
</script>

<template>
  <section class="reqs">
    <h3 class="reqs__title">
      转正四项
      <span class="reqs__count">{{ doneCount }} / 4 已齐备</span>
    </h3>
    <p class="reqs__note">
      四项<strong>缺一不可</strong>。这不是流程繁琐：缺合同收真钱会产生无合同依据的结算；
      缺费率确认书则无计费依据；缺保证金则欠缴风险无兜底；缺尽调则主体真实性无人背书。
    </p>

    <ul class="reqs__list">
      <li v-for="item in view" :key="item.key" class="reqs__item" :class="{ 'is-done': item.done }">
        <span class="reqs__glyph" aria-hidden="true">{{ item.done ? '✓' : '○' }}</span>
        <span class="reqs__body">
          <span class="reqs__label">{{ item.label }}</span>
          <span class="reqs__hint">{{ item.hint }}</span>
        </span>
        <span class="reqs__state">{{ item.done ? '已齐备' : '待补齐' }}</span>
      </li>
    </ul>

    <p v-if="!passed" class="reqs__gaps">
      还缺 {{ gaps.length }} 项：<strong>{{ gaps.join('、') }}</strong>。
    </p>
    <p v-else class="reqs__ready">
      四项已齐备，可以发起转正。转正后开生产号源，交易与结算从零起算，沙箱数据保留用于回归。
    </p>
  </section>
</template>

<style scoped>
.reqs {
  padding: 16px 18px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.reqs__title {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  margin: 0 0 6px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.reqs__count {
  color: var(--ink-3);
  font-weight: 400;
  font-size: var(--text-label);
}

.reqs__note {
  margin: 0 0 var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.reqs__note strong {
  color: var(--ink-2);
}

.reqs__list {
  display: grid;
  gap: var(--space-2);
  padding: 0;
  margin: 0;
  list-style: none;
}

.reqs__item {
  display: grid;
  gap: var(--space-2);
  grid-template-columns: 16px minmax(0, 1fr) auto;
  align-items: center;
  padding: 10px 12px;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.reqs__item.is-done {
  background: var(--up-soft);
}

.reqs__glyph {
  color: var(--ink-4);
  font-size: 12px;
}

.reqs__item.is-done .reqs__glyph {
  color: var(--up);
}

.reqs__body {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.reqs__label {
  color: var(--ink-1);
  font-weight: 500;
  font-size: var(--text-body);
}

.reqs__hint {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.reqs__state {
  color: var(--warn);
  font-size: var(--text-label);
}

.reqs__item.is-done .reqs__state {
  color: var(--up);
}

.reqs__gaps,
.reqs__ready {
  padding: 10px 12px;
  margin: var(--space-3) 0 0;
  font-size: var(--text-body);
  line-height: 1.7;
  border: 1px solid;
  border-radius: var(--radius-sm);
}

.reqs__gaps {
  color: var(--warn);
  background: var(--warn-soft);
  border-color: var(--warn-border);
}

.reqs__ready {
  color: var(--up);
  background: var(--up-soft);
  border-color: var(--up-border);
}
</style>
