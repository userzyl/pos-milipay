<script setup lang="ts">
import { computed, ref } from 'vue'
import { checkMappings, type MappingRow } from '@/api/mapping'
import {
  PLATFORM_NO_PATTERNS,
  multiSubIdMerchants,
  platformNoHit,
  platformNoSuspects
} from './mapping-anomaly'

/**
 * 台账异常自检（需求 §4.13.5、AUD-03、AUD-10）。
 *
 * 三条红线各自成块，不合成"正常 / 异常"总开关：处置路径完全不同。
 * 第四块是「规则自查」：粘贴一个子商户号就能看到会不会被拒，
 * 把写在需求里的红线变成运营当下可操作的东西。
 *
 * 判定来源分两处，刻意不重复实现：
 * - 「子商户号跨商户共用」「缺回执」直接复用 `@/api/mapping` 的 `checkMappings`，
 *   那是平台唯一一份判定，页面再写一套必然会与之漂移；
 * - 「一商户多号」是需求 §4.13.5 单列的红线，`checkMappings` 未覆盖（它按
 *   `(渠道, 子商户号)` 去重，看不到"同一 mch_no 多个 sub_mch_id"），
 *   所以由 `multiSubIdMerchants` 补齐。
 */
const props = defineProps<{ rows: readonly MappingRow[] }>()

const multi = computed(() => multiSubIdMerchants(props.rows))
const suspects = computed(() => platformNoSuspects(props.rows))
const apiChecks = computed(() => checkMappings(props.rows))

const checks = computed<
  readonly { key: string; label: string; passed: boolean; detail: string }[]
>(() => [
  {
    key: 'one-merchant-one-id',
    label: '一商户一号：同一平台商户号只对应一个子商户号',
    passed: multi.value.size === 0,
    detail:
      multi.value.size === 0
        ? '本页每个平台商户号都只对应一个渠道子商户号'
        : `${multi.value.size} 个商户号关联了多个子商户号（${[...multi.value.keys()].join('、')}）：同一商户重复报备会让交易身份随批次漂移，事后无法按商户对平`
  },
  ...apiChecks.value.map((item) => ({
    key: item.key,
    label: item.label,
    passed: item.passed,
    detail: item.detail
  }))
])

const probe = ref('')
const probeView = computed<{ kind: 'hit' | 'clear' | 'idle'; text: string }>(() => {
  const value = probe.value.trim()
  if (!value) return { kind: 'idle', text: '' }
  const hit = platformNoHit(value)
  return hit
    ? {
        kind: 'hit',
        text: `${value} 命中${hit}平台商户号号段：不能拿平台商户号代替子商户号，否则资金进平台账户。下单前置校验会直接拒绝并告警。`
      }
    : {
        kind: 'clear',
        text: `${value} 未命中已知平台号段。但"看起来不像"不等于合规：判定发生在下单前置的四方一致性校验（商户 ↔ 号源 ↔ 应用标识 ↔ 子商户号），这里只做提前告警。`
      }
})
</script>

<template>
  <section class="anomaly" aria-label="台账自检">
    <header class="anomaly__head">
      <h2 class="anomaly__title">台账自检</h2>
      <p class="anomaly__hint">
        逐项给结论，不合成总开关：「一商户一号」被违反与「缺回执」的处置路径完全不同。
      </p>
    </header>

    <ul class="anomaly__list">
      <li
        v-for="item in checks"
        :key="item.key"
        class="anomaly__item"
        :class="item.passed ? 'is-ok' : 'is-bad'"
      >
        <div class="anomaly__item-head">
          <span class="anomaly__mark" aria-hidden="true">{{ item.passed ? '✓' : '✕' }}</span>
          <strong>{{ item.label }}</strong>
        </div>
        <p class="anomaly__detail">{{ item.detail }}</p>
      </li>
      <li class="anomaly__item" :class="suspects.length === 0 ? 'is-ok' : 'is-bad'">
        <div class="anomaly__item-head">
          <span class="anomaly__mark" aria-hidden="true">{{ suspects.length === 0 ? '✓' : '✕' }}</span>
          <strong>疑似用平台号代替子商户号</strong>
          <span class="anomaly__count">{{ suspects.length }} 条</span>
        </div>
        <p class="anomaly__detail">
          <template v-if="suspects.length === 0">
            没有子商户号命中平台商户号号段（{{
              PLATFORM_NO_PATTERNS.map((item) => `${item.channel} ${item.pattern.source}`).join(' / ')
            }}）。
          </template>
          <template v-else>
            {{ suspects.map((item) => `${item.mchName}（${item.subMchId}）`).join('、') }}
            命中平台号段：不能拿平台商户号代替子商户号，否则资金进平台账户。
          </template>
        </p>
      </li>
    </ul>

    <div class="probe">
      <label class="field">
        <span>规则自查：粘贴一个子商户号，看它会不会被拒</span>
        <input v-model="probe" placeholder="如 1900008888（微信平台商户号）或 1002600001" />
      </label>
      <p v-if="probeView.text" class="probe__result" :class="`is-${probeView.kind}`">
        {{ probeView.text }}
      </p>
      <p class="probe__note">
        注意：微信子商户号本身多为 <span class="mono">10</span> 开头的 10 位数字，所以不按"以 10 开头"判异常——
        那会把整张台账标红。这里只认各渠道平台号的特征号段。
      </p>
    </div>
  </section>
</template>

<style scoped>
.anomaly {
  padding: var(--space-4) var(--space-5);
  margin-top: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.anomaly__head {
  margin-bottom: var(--space-3);
}

.anomaly__title {
  margin: 0 0 var(--space-1);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.anomaly__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.anomaly__list {
  display: grid;
  gap: var(--space-2);
  padding: 0;
  margin: 0 0 var(--space-3);
  list-style: none;
}

.anomaly__item {
  padding: var(--space-3);
  background: var(--panel-2);
  border-left: 3px solid var(--up);
  border-radius: var(--radius-sm);
}

.anomaly__item.is-bad {
  background: var(--down-soft);
  border-left-color: var(--down);
}

.anomaly__item-head {
  display: flex;
  gap: var(--space-2);
  align-items: center;
}

.anomaly__mark {
  color: var(--up);
  font-weight: 600;
}

.anomaly__item.is-bad .anomaly__mark {
  color: var(--down);
}

.anomaly__item-head strong {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.anomaly__count {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  font-variant-numeric: tabular-nums;
}

.anomaly__detail {
  margin: var(--space-1) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.probe {
  padding: var(--space-3);
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.probe__result {
  padding: var(--space-2) var(--space-3);
  margin: var(--space-2) 0 0;
  font-size: var(--text-label);
  line-height: 1.7;
  border-left: 3px solid var(--up);
}

.probe__result.is-hit {
  color: var(--down);
  background: var(--down-soft);
  border-left-color: var(--down);
}

.probe__result.is-clear {
  color: var(--ink-2);
  background: var(--bg);
}

.probe__note {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}

.mono {
  font-family: var(--font-mono);
}
</style>
