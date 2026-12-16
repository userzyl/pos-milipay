<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { fetchRouteRules, type RouteRule } from '@/api/route'
import { session } from '@/stores/instance'
import RouteRuleListPanel from '../RouteRuleListPanel.vue'

/**
 * P-OP-05 路由规则（独立页面）。
 *
 * 从 `RouteRulesView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页自己取规则列表——不再由父组件取一份数据喂给 4 个子视图。
 *
 * 为什么 `RouteRuleListPanel` 保留 `rows`/`loading`/`errorMessage` 三个 props
 * 而不是让它自己取数：它是「列表 + 行内动作 + 表单」的复合面板，
 * 页面层对列表状态有额外需求（刷新后同步提示条）。取数归属放在页面层，
 * 面板保持纯展示，更容易复用与测试。
 */
const auth = session().auth
const canRead = auth.can('route.rule.read')

const { rows, status, errorMessage, load } = useList<RouteRule>(fetchRouteRules)
const notify = ref('')

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <CrudPage
    title="路由规则"
    description="规则决定走哪条路。按优先级从高到低逐条比对场景、类目、金额区间与地域，命中即停。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「路由规则」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />

    <template v-else>
      <p v-if="notify" class="page__info" role="status">{{ notify }}</p>
      <!-- 错态在页面层显式给出：面板只把 loading 传进表格，
           errorMessage 由其父级渲染（旧聚合页也是这么做的）。 -->
      <p v-if="status === 'error'" class="page__error" role="alert">{{ errorMessage }}</p>
      <RouteRuleListPanel
        :rows="rows"
        :loading="status === 'loading'"
        :error-message="errorMessage"
        @refresh="load"
        @notify="notify = $event"
      />
    </template>

    <template #band>
      <div class="route-rules-band__item">
        <span class="route-rules-band__label">匹配顺序</span>
        <p class="route-rules-band__hint">
          按优先级从高到低逐条比对，命中即停；没有命中任何规则时走默认通道。
        </p>
      </div>
      <div class="route-rules-band__item">
        <span class="route-rules-band__label">规则的生命周期</span>
        <p class="route-rules-band__hint">
          停用后不再被匹配，但历史决策记录保留，可按单号回查当时命中了哪条。
        </p>
      </div>
      <div class="route-rules-band__item">
        <span class="route-rules-band__label">改规则的影响</span>
        <p class="route-rules-band__hint">
          规则变更立即影响新交易的路由结果，在途交易不重算。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.route-rules-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.route-rules-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.route-rules-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
