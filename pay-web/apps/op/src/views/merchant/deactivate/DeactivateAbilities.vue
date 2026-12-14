<script setup lang="ts">
import { PRESERVED_ABILITIES } from '@/api/deactivate'

/**
 * 停用后仍可用的四项能力（`DeactivateView` 子组件）。
 *
 * 这一块必须存在且必须显眼，原因是它防的是**过度处置**：
 * 如果不写清"停用后钱仍然查得到、退得出去"，运营会以为停用等于全停，
 * 于是在停用前赶着把所有在途都处置掉——后者比"不敢停用"更糟。
 *
 * 边界一句话：禁的是**新业务写**（新交易/进件/号源/应用/配置变更/新增退款受理），
 * 不是平台履约写（退款、对账、查询、结算）。
 */
</script>

<template>
  <section class="card">
    <h2 class="card__title">停用后仍然可用的四项能力</h2>
    <p class="card__note">
      这是"租户侧只读"，不是"平台侧只读"：不写清这一条，运营会以为停用之后钱就查不了了，
      于是不敢停用该停的主体，或者在停用前赶着把在途全部处置掉——后者比前者更糟。
    </p>
    <ul class="abilities">
      <li v-for="item in PRESERVED_ABILITIES" :key="item.key">
        <strong>{{ item.label }}</strong>
        <span>{{ item.detail }}</span>
      </li>
    </ul>
    <p class="abilities__foot">
      禁止的是：新交易、新进件、新号源、新应用、配置/费率/密钥变更、新增退款受理等<strong>新业务写</strong>。
      平台履约写必须用平台岗位账号，并记"停用主体 + 实际操作人 + 审批单号 + 原因码"。
    </p>
  </section>
</template>

<style scoped>
.card {
  padding: 16px 18px;
  margin-bottom: 14px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-left: 3px solid var(--up);
  border-radius: var(--radius-md);
}

.card__title {
  margin: 0 0 10px;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.card__note {
  margin: 0 0 12px;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}

.abilities {
  display: grid;
  gap: 10px;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  margin: 0;
  padding: 0;
  list-style: none;
}

.abilities li {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  background: var(--up-soft);
  border-radius: var(--radius-sm);
}

.abilities strong {
  color: var(--up);
  font-weight: 600;
  font-size: var(--text-body);
}

.abilities span {
  color: var(--ink-2);
  font-size: 11px;
  line-height: 1.6;
}

.abilities__foot {
  margin: 12px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
