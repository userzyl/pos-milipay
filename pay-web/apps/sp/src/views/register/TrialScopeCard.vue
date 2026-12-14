<script setup lang="ts">
import { TRIAL_DAYS, TRIAL_EXCLUDED } from '@/api/partner-onboard'
import { TRIAL_RULES } from './register-steps'

/**
 * 试用能力边界卡（需求 §5.1.1「试用期能力边界」「试用期能否收真钱」）。
 *
 * 这张卡放在**提交之前**而不是结果页之后：注册者需要在决定提交前就知道
 * "试用不能收真钱"。放到结果页等于先斩后奏——用户填完资料才发现拿不到生产收款，
 * 会认为平台在隐瞒。
 *
 * "为什么不给真钱"的理由必须完整写出。这条限制最容易被当成流程冗余，
 * 只有把代价（无合同放款 / 商户投诉）摆出来，它才不会被要求特批。
 */
defineProps<{ compact?: boolean }>()
</script>

<template>
  <section class="scope" :class="{ 'is-compact': compact }" aria-label="试用期能力边界">
    <h3 class="scope__title">试用期能做什么、不能做什么</h3>

    <div class="scope__cols">
      <div class="scope__col is-can">
        <p class="scope__head">
          <span class="scope__glyph" aria-hidden="true">✓</span>
          可以
        </p>
        <ul class="scope__list">
          <li>登录控制台、查看经营概览与文档</li>
          <li>开通沙箱环境，跑通一笔测试支付</li>
          <li>建试用商户（受套餐上限约束）</li>
          <li>使用平台测试号源联调</li>
        </ul>
      </div>

      <div class="scope__col is-cannot">
        <p class="scope__head">
          <span class="scope__glyph" aria-hidden="true">✕</span>
          不可以
        </p>
        <ul class="scope__list">
          <li><strong>不能收真钱</strong>：只有沙箱与测试号源，没有生产渠道号源</li>
          <li v-for="item in TRIAL_EXCLUDED" :key="item">不含「{{ item }}」</li>
          <li>不能申请生产环境商户上线</li>
        </ul>
      </div>
    </div>

    <div class="scope__reasons">
      <p class="scope__reason">
        <strong>为什么试用期不给收真钱：</strong>{{ TRIAL_RULES.noRealMoney }}
      </p>
      <p class="scope__reason">
        <strong>试用期时长：</strong>{{ TRIAL_RULES.duration }}当前统一配置为
        <strong>{{ TRIAL_DAYS }} 个自然日</strong>，到期前 7 天会提醒转正。
      </p>
      <p class="scope__reason">
        <strong>数据怎么算：</strong>{{ TRIAL_RULES.dataContinuity }}
      </p>
      <p class="scope__reason">
        <strong>重复注册：</strong>{{ TRIAL_RULES.duplicate }}
      </p>
    </div>
  </section>
</template>

<style scoped>
.scope {
  padding: 16px 18px 18px;
  margin-bottom: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.scope.is-compact {
  padding: 12px 14px 14px;
  box-shadow: none;
}

.scope__title {
  margin: 0 0 var(--space-3);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.scope__cols {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
}

.scope__col {
  padding: 12px 14px;
  border: 1px solid;
  border-radius: var(--radius-sm);
}

.scope__col.is-can {
  background: var(--up-soft);
  border-color: var(--up-border);
}

.scope__col.is-cannot {
  background: var(--warn-soft);
  border-color: var(--warn-border);
}

.scope__head {
  display: flex;
  gap: 6px;
  align-items: center;
  margin: 0 0 6px;
  font-weight: 600;
  font-size: var(--text-body);
}

.scope__col.is-can .scope__head {
  color: var(--up);
}

.scope__col.is-cannot .scope__head {
  color: var(--warn);
}

.scope__glyph {
  font-size: 12px;
}

.scope__list {
  padding-left: 18px;
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.8;
}

.scope__list strong {
  color: var(--warn);
}

.scope__reasons {
  display: grid;
  gap: var(--space-2);
  margin-top: var(--space-3);
}

.scope__reason {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.75;
}

.scope__reason strong {
  color: var(--ink-2);
}
</style>
