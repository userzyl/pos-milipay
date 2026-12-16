<script setup lang="ts">
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import DeptPanel from '../../DeptPanel.vue'

/** P-OP-11 部门（独立页面）。从 `GovernView.vue` 的页签视图拆出。 */
const auth = session().auth
const canRead = auth.can('sys.dept.read')
</script>

<template>
  <CrudPage
    title="部门"
    description="组织架构的层级节点。部门决定数据域的归属，也决定审批流往谁那里走。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「部门」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <DeptPanel v-else />

    <template #band>
      <div class="dept-band__item">
        <span class="dept-band__label">部门决定数据域</span>
        <p class="dept-band__hint">
          人员挂在哪个部门，决定他能看到哪些主体的数据；跨部门查看需要额外授权。
        </p>
      </div>
      <div class="dept-band__item">
        <span class="dept-band__label">部门影响审批流</span>
        <p class="dept-band__hint">
          审批流按部门层级往上找审批人，部门挂错会导致审批走到不相干的人那里。
        </p>
      </div>
      <div class="dept-band__item">
        <span class="dept-band__label">撤部门前先迁人</span>
        <p class="dept-band__hint">
          部门下还有人员时不能直接撤；先调岗再撤，否则人员会变成"无归属"。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.dept-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.dept-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.dept-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
