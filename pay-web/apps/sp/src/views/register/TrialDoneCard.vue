<script setup lang="ts">
import { computed } from 'vue'
import { formatDate } from '@pos-web/shared'
import { PayStatusTag } from '@pos-web/ui'
import { TRIAL_DAYS, TRIAL_EXCLUDED, type TrialStatus } from '@/api/partner-onboard'

/**
 * 注册成功结果卡（需求 §5.1.1 第④步：建租户 + 置 TRIAL + 发试用套餐）。
 *
 * 成功页最容易做错的是只给一句"注册成功"。这里必须给出**四件确定的事实**：
 * 哪个租户号、到期具体哪一天、剩余几天、能做什么不能做什么。
 * 少任何一件，服务商都会去问客服。
 */
const props = defineProps<{ status: TrialStatus }>()

const emit = defineEmits<{ 'go-trial': []; 'register-another': [] }>()

const days = computed(() =>
  props.status.remaining_days > 0 ? props.status.remaining_days : TRIAL_DAYS
)
</script>

<template>
  <section class="done" aria-label="开通结果">
    <header class="done__head">
      <span class="done__glyph" aria-hidden="true">✓</span>
      <div>
        <h2 class="done__title">试用已开通，可以用沙箱跑第一笔了</h2>
        <p class="done__sub">
          {{ status.sp_name }} · 服务商号 {{ status.sp_no }}
          <PayStatusTag kind="tenant" :code="status.status" />
        </p>
      </div>
    </header>

    <dl class="done__facts">
      <div class="done__fact">
        <dt>租户号</dt>
        <dd>{{ status.tenant_id }}</dd>
      </div>
      <div class="done__fact">
        <dt>试用到期</dt>
        <dd>{{ formatDate(status.expire_at) }}</dd>
      </div>
      <div class="done__fact">
        <dt>剩余天数</dt>
        <dd><strong>{{ days }}</strong> 天</dd>
      </div>
      <div class="done__fact">
        <dt>商户上限</dt>
        <dd>{{ status.merchant_limit }} 个（已建 {{ status.merchant_count }}）</dd>
      </div>
      <div class="done__fact">
        <dt>号源上限</dt>
        <dd>{{ status.source_limit }} 个（已配 {{ status.source_count }}）</dd>
      </div>
    </dl>

    <div class="done__warn">
      <p class="done__warn-title">
        <span aria-hidden="true">!</span>
        现在这 {{ days }} 天里收不到真钱
      </p>
      <p class="done__warn-text">
        试用租户只开沙箱与平台测试号源，<strong>没有生产渠道号源</strong>。
        这不是配置遗漏：未签约主体的真实收单会变成"钱到了但没有合同依据"——
        不结则商户投诉，结则等于无合同放款。转正后才会开生产号源。
      </p>
      <p class="done__warn-text">
        试用不含：<strong>{{ TRIAL_EXCLUDED.join(' / ') }}</strong>。
      </p>
    </div>

    <div class="done__actions">
      <button type="button" class="done__primary" @click="emit('go-trial')">
        查看试用状态与转正进度
      </button>
      <button type="button" class="done__ghost" @click="emit('register-another')">
        再注册另一主体
      </button>
    </div>
  </section>
</template>

<style scoped>
.done {
  padding: 18px 20px 20px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.done__head {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--border);
}

.done__glyph {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  color: var(--up);
  font-size: 14px;
  background: var(--up-soft);
  border-radius: var(--radius-pill);
}

.done__title {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.done__sub {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  margin: 4px 0 0;
  color: var(--ink-3);
  font-size: var(--text-body);
}

.done__facts {
  display: grid;
  gap: var(--space-2) var(--space-4);
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  margin: var(--space-3) 0 0;
}

.done__fact dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.done__fact dd {
  margin: 2px 0 0;
  color: var(--ink-1);
  font-variant-numeric: tabular-nums;
  font-size: var(--text-body);
}

.done__warn {
  padding: 12px 14px;
  margin-top: var(--space-3);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.done__warn-title {
  display: flex;
  gap: 6px;
  align-items: center;
  margin: 0 0 6px;
  color: var(--warn);
  font-weight: 600;
  font-size: var(--text-body);
}

.done__warn-text {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}

.done__warn-text + .done__warn-text {
  margin-top: 6px;
}

.done__warn-text strong {
  color: var(--warn);
}

.done__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  margin-top: var(--space-4);
}

.done__primary {
  height: 36px;
  padding: 0 20px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.done__ghost {
  height: 36px;
  padding: 0 18px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.done__ghost:hover {
  color: var(--accent);
  border-color: var(--accent);
}
</style>
