<script setup lang="ts">
import { PRESERVED_ABILITIES } from '@/api/partner-ext'

/**
 * 申请前影响面人工核对清单（P-SP-11 的子组件，需求 §6.13.2）。
 *
 * 后端没有 GET /v1/partner/merchants/deactivate-preview 端点，拿不到在途/退款/
 * 待结算的真实数值。**不伪造数值**：这里退化为一份可归因的核对清单，
 * 明确告诉操作者「这些数系统现在给不了，你必须自己去渠道侧核对」。
 *
 * 清单保留两个不可省的内容：
 * 1. 核对项（在途 / 未结退款 / 待结算 / 绑定关系）——停用前必须看清的对象；
 * 2. 停用后仍保留的四项能力（退款/对账/查询/结算）——不写清会让服务商不敢停该停的商户。
 */
const CHECK_ITEMS = [
  {
    key: 'IN_TRANSIT',
    label: '在途交易',
    detail: '到渠道侧查清支付中/退款中/分账中的笔数与金额，留存处置人。停用不影响它们继续收敛。'
  },
  {
    key: 'REFUND',
    label: '未结退款',
    detail: '确认未结退款笔数与承接人；停用后退款仍可执行，但需商户主动发起。'
  },
  {
    key: 'SETTLE',
    label: '待结算',
    detail: '核对当前待结算金额。停用后结算仍按原周期出账，不会被扣住。'
  },
  {
    key: 'BINDING',
    label: '绑定关系',
    detail: '确认号源与门店绑定关系。停用后保留，恢复时不必重新配置。'
  }
] as const
</script>

<template>
  <div class="manual">
    <p class="manual__why" role="note">
      当前系统没有「停用影响面」的自动预览接口，无法给出在途笔数、未结退款与待结算金额的真实值。
      为避免展示假数据误导决策，请在提交前按下表逐项到渠道侧人工核对；核对完成再在下方勾选确认。
    </p>

    <dl class="checklist">
      <div v-for="item in CHECK_ITEMS" :key="item.key" class="checklist__item">
        <dt>{{ item.label }}</dt>
        <dd>{{ item.detail }}</dd>
      </div>
    </dl>

    <div class="preserved">
      <span class="preserved__label">停用后仍保留的能力：</span>
      <span v-for="item in PRESERVED_ABILITIES" :key="item.key" class="preserved__tag">
        {{ item.label }}
      </span>
    </div>
    <p class="preserved__note">停用 = 停止新增交易，不是全停；上述四项由承接人继续执行。</p>
  </div>
</template>

<style scoped>
.manual__why {
  padding: 10px 12px;
  margin: 0 0 12px;
  color: var(--warn);
  font-size: var(--text-body);
  line-height: 1.6;
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.checklist {
  display: grid;
  gap: 12px;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  margin: 0 0 14px;
}

.checklist__item {
  padding: 10px 12px;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.checklist__item dt {
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.checklist__item dd {
  margin: 4px 0 0;
  color: var(--ink-3);
  font-size: 11px;
  line-height: 1.5;
}

.preserved {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-bottom: 6px;
}

.preserved__label {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.preserved__tag {
  padding: 2px 8px;
  color: var(--up);
  font-size: 11px;
  background: var(--up-soft);
  border-radius: var(--radius-pill);
}

.preserved__note {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
