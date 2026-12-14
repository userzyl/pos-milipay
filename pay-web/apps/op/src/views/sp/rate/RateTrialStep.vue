<script setup lang="ts">
import { computed } from 'vue'
import type { MerchantRateView, RateTrialResult } from '@/api/rate'
import { formatBp, type RateIdentityResult } from '@/api/rate-rules'

/**
 * 第 1 步：试算（需求 §5.7.3）。
 *
 * 试算要回算三件事，缺一件商务就没法决定要不要调：
 * ① 恒等式是否成立；② 商户月均手续费变多少；③ 影响多少笔订单。
 *
 * 同时把"可调区间"和"最低成本"摆在输入框边上——
 * 服务商自助调价时只能看到区间与结果值，看不到成本构成（§5.7.6 验收第 7 条），
 * 所以这里显示的是「最低可设费率」，不是"成本 + 留存"的拆解。
 */
const props = defineProps<{
  target: MerchantRateView
  trial: RateTrialResult | null
  liveIdentity: RateIdentityResult | null
  rangeError: string
  busy: boolean
  canTrial: boolean
}>()

const targetBp = defineModel<string>('targetBp', { required: true })

const emit = defineEmits<{ trial: [] }>()

const minRate = computed(() => formatBp(props.target.self_min_bp))
const maxRate = computed(() => formatBp(props.target.self_max_bp))
const lowestCost = computed(() => formatBp(props.target.min_cost_bp))
</script>

<template>
  <section class="step">
    <h4 class="step__title">
      <span class="step__no">1</span>试算
      <span class="step__hint">不落库、不产生版本</span>
    </h4>
    <div class="step__body">
      <label class="field">
        <span>目标费率（bp 万分比整数）</span>
        <input v-model="targetBp" inputmode="numeric" />
      </label>

      <dl class="kv">
        <div>
          <dt>可调区间</dt>
          <dd class="tabular">{{ minRate }} ~ {{ maxRate }}</dd>
        </div>
        <div>
          <dt>最低可设费率</dt>
          <dd class="tabular">{{ lowestCost }}</dd>
        </div>
        <div>
          <dt>恒等式</dt>
          <dd>
            <span v-if="liveIdentity" :class="liveIdentity.holds ? 'is-ok' : 'is-bad'">
              {{ liveIdentity.holds ? '成立' : '不成立' }}
            </span>
            <span v-else class="is-quiet">—</span>
          </dd>
        </div>
        <div>
          <dt>平台留存（推导）</dt>
          <dd class="tabular">
            {{ liveIdentity ? formatBp(liveIdentity.derived_keep_bp) : '—' }}
          </dd>
        </div>
      </dl>

      <p v-if="rangeError" class="field-error" role="alert">! {{ rangeError }}</p>
      <p v-else-if="liveIdentity && !liveIdentity.holds" class="field-error" role="alert">
        ! {{ liveIdentity.reason }}
      </p>

      <button type="button" class="button is-ghost" :disabled="!canTrial" @click="emit('trial')">
        {{ busy ? '试算中' : '试算' }}
      </button>

      <template v-if="trial">
        <dl class="kv">
          <div>
            <dt>月均手续费变化</dt>
            <dd class="tabular">
              {{ trial.monthly_fee_delta_amount_display }}<span class="unit">元</span>
              <span class="is-quiet">（{{ trial.monthly_fee_delta_display }}）</span>
            </dd>
          </div>
          <div>
            <dt>受影响订单量</dt>
            <dd class="tabular">{{ trial.affected_order_count }} 笔</dd>
          </div>
          <div>
            <dt>试算留存</dt>
            <dd class="tabular">{{ trial.platform_keep_display }}</dd>
          </div>
        </dl>
        <p v-if="!trial.holds" class="field-error" role="alert">! {{ trial.reason }}</p>
      </template>
    </div>
  </section>
</template>

<style scoped>
.step {
  padding: var(--space-3) var(--space-4) var(--space-4);
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.step__title {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  margin: 0 0 var(--space-3);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label);
}

.step__no {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  background: var(--bg);
  border-radius: var(--radius-pill);
}

.step__hint {
  margin-left: auto;
  color: var(--ink-3);
  font-weight: 400;
  font-size: var(--text-label-sm);
}

.step__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  align-items: flex-start;
}

.kv {
  display: grid;
  gap: 0 var(--space-5);
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  width: 100%;
  margin: 0;
}

.kv > div {
  display: grid;
  gap: var(--space-2);
  grid-template-columns: 110px minmax(0, 1fr);
  padding: var(--space-2) 0;
  border-bottom: 1px solid var(--border);
}

.kv dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.kv dd {
  margin: 0;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.is-ok {
  color: var(--up);
}

.is-bad {
  color: var(--down);
}

.is-quiet {
  color: var(--ink-4);
}

.unit {
  margin-left: 3px;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.field-error {
  margin: 0;
  color: var(--down);
  font-size: var(--text-label-sm);
  line-height: 1.65;
}

.button {
  height: 32px;
  padding: 0 var(--space-4);
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.button:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}
</style>
