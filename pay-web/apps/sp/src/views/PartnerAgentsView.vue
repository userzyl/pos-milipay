<script setup lang="ts">
import { session } from '@/stores/instance'
import AgentsPanel from './AgentsPanel.vue'
import PromotersPanel from './PromotersPanel.vue'

/** P-SP-05 代理与推广员；只本服务商数据。 */
const auth = session().auth
const readonly = auth.readonly === true
const canAgentRead = auth.can('sp.agent.read')
const canAgentCreate = auth.can('sp.agent.create') && !readonly
const canAgentStatus = auth.can('sp.agent.status') && !readonly
const canPromoterRead = auth.can('sp.promoter.read')
const canPromoterCreate = auth.can('sp.promoter.create') && !readonly
const canPromoterStatus = auth.can('sp.promoter.status') && !readonly
const canPromoterRelations = auth.can('sp.promoter.relation.read')
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">代理与推广员</h1>
      <p class="page__hint">只显示本服务商代理/推广员与归属关系；不显示其他服务商数据与成本项。</p>
    </header>

    <AgentsPanel v-if="canAgentRead" :can-create="canAgentCreate" :can-status="canAgentStatus" />
    <PromotersPanel
      v-if="canPromoterRead"
      :can-create="canPromoterCreate"
      :can-status="canPromoterStatus"
      :can-relations="canPromoterRelations"
    />
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}

.page__hint {
  margin: 0;
  color: var(--pay-color-text-secondary);
}
</style>
