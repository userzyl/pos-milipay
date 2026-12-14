<script setup lang="ts">
import { computed } from 'vue'
import { combineGaps, combineReady, type CombinePreconditions } from '@/api/dm-admin'

/**
 * 合单四前置闸门（`DmStepCapability` 子组件）。
 *
 * 四条前置分成两类，这个区分是这一屏最重要的事：
 * - `协议允许`、`独立结算已配置`：本向导 ②③ 步自己写下的服务端事实，直接读；
 * - `渠道支持`、`风控通过`：结论在本页之外（渠道能力矩阵 / 风控名单）。
 *   本页没有对应接口，因此做成**运营显式勾选确认**并注明去哪个页面核对，
 *   而不是由前端猜一个 true——猜 true 会让"四前置已满足"这句话变成假的。
 *
 * 判定口径只有 `combineReady()` / `combineGaps()` 一处：父组件用同一份
 * `value` 决定"合单能否开启"，本组件用它渲染缺口，两侧不各算一遍。
 *
 * A-01-g：每条用 `✓ / ○` 字符 + 文案双通道，灰度下仍可判定。
 */
const props = defineProps<{
  value: CombinePreconditions
  canWrite: boolean
}>()

/**
 * 两条"页面之外"的结论只能由运营确认，因此用双向绑定单独承放。
 * 它们同时回写到父组件的 `value`，所以这里只负责渲染与改值。
 */
const attestation = defineModel<{ channel_supports: boolean; risk_clear: boolean }>(
  'attestation',
  { required: true }
)

const ready = computed(() => combineReady(props.value))
const gaps = computed(() => combineGaps(props.value))
</script>

<template>
  <section class="block">
    <h4 class="block__title">合单四前置（缺一不许开启）</h4>
    <ul class="gates">
      <li :data-ok="value.protocol_signed">
        <span class="gates__mark" aria-hidden="true">{{ value.protocol_signed ? '✓' : '○' }}</span>
        协议允许（渠道协议已签）
        <span class="gates__src">来源：本向导第 ② 步的签约结果</span>
      </li>
      <li :data-ok="value.settle_configured">
        <span class="gates__mark" aria-hidden="true">{{ value.settle_configured ? '✓' : '○' }}</span>
        商户已完成独立结算配置
        <span class="gates__src">来源：本向导第 ③ 步的结算配置结果</span>
      </li>
      <li :data-ok="value.channel_supports">
        <label class="gates__confirm">
          <input v-model="attestation.channel_supports" type="checkbox" :disabled="!canWrite" />
          <span class="gates__mark" aria-hidden="true">{{
            value.channel_supports ? '✓' : '○'
          }}</span>
          渠道支持合单
        </label>
        <span class="gates__src">
          来源：渠道能力矩阵。本页无该接口，须由运营到「渠道列表 → 能力」核对后勾选；未核对不得勾。
        </span>
      </li>
      <li :data-ok="value.risk_clear">
        <label class="gates__confirm">
          <input v-model="attestation.risk_clear" type="checkbox" :disabled="!canWrite" />
          <span class="gates__mark" aria-hidden="true">{{ value.risk_clear ? '✓' : '○' }}</span>
          风控通过（无限制新增）
        </label>
        <span class="gates__src">
          来源：风控名单 / 规则命中结果。本页无该接口，须由运营到「风控与合规」核对后勾选；未核对不得勾。
        </span>
      </li>
    </ul>
    <p v-if="!ready" class="gates__gaps">
      当前缺口：{{ gaps.join('、') }}。缺口存在时合单开关无法开启。
    </p>
    <p v-else class="gates__ok">四前置已满足，合单可以开启。</p>
  </section>
</template>

<style scoped>
.block {
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--panel-2);
  border-radius: var(--radius-md);
}

.block__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label-sm);
  letter-spacing: 0.06em;
}

.gates {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}

.gates li {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: baseline;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}

.gates__mark {
  color: var(--down);
  font-weight: 600;
}

.gates li[data-ok='true'] .gates__mark {
  color: var(--up);
}

.gates__confirm {
  display: inline-flex;
  gap: var(--space-2);
  align-items: center;
  color: var(--ink-1);
  font-weight: 500;
  cursor: pointer;
}

.gates__src {
  flex: 1 1 100%;
  padding-left: var(--space-4);
  color: var(--ink-3);
  font-size: var(--text-label);
}

.gates__gaps {
  margin: var(--space-2) 0 0;
  color: var(--down);
  font-size: var(--text-label);
}

.gates__ok {
  margin: var(--space-2) 0 0;
  color: var(--up);
  font-size: var(--text-label);
}
</style>
