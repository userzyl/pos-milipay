<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { CrudPage } from '@pos-web/ui'
import { session } from '@/stores/instance'

/**
 * P-OP-11 平台治理（入口页）。
 *
 * 原实现是「11 个页签一个 URL」，用户裁决「页内页签全部删除，功能只从侧栏进」后，
 * 每个功能都成了独立页面：
 *   人员与权限：账号 / 人员 / 部门 / 岗位 / 角色与权限 / 审批中心 / 代操作
 *   配置与运维：配置与公告 / 告警与工单 / 任务定义管理
 *   审计与导出：日志中心 / 统一导出中心
 *
 * 本页保留为 P-OP-11 的落点（`meta.pageId` 需要它），作用是**给治理模块一个总览入口**
 * 并说明"哪件事该去哪个页面"，而不是再塞一遍功能。
 */
const auth = session().auth
const router = useRouter()

interface Entry {
  readonly label: string
  readonly path: string
  readonly description: string
  readonly permission: string
}

const ENTRIES: readonly Entry[] = [
  {
    label: '账号',
    path: '/admin/govern/accounts',
    description: '谁能登录平台、属于哪个主体、有哪些角色',
    permission: 'gov.account.read'
  },
  {
    label: '人员',
    path: '/admin/govern/users',
    description: '组织树上的在职人员（与账号不同：人员是在职记录）',
    permission: 'sys.user.read'
  },
  {
    label: '部门',
    path: '/admin/govern/depts',
    description: '组织架构层级，决定数据域归属与审批走向',
    permission: 'sys.dept.read'
  },
  {
    label: '岗位',
    path: '/admin/govern/posts',
    description: '职责的抽象，同一岗位默认拿同一组角色',
    permission: 'sys.post.read'
  },
  {
    label: '角色与权限',
    path: '/admin/govern/roles',
    description: '权限的集合；账号通过角色获得权限',
    permission: 'gov.role.read'
  },
  {
    label: '审批中心',
    path: '/admin/govern/approvals',
    description: '所有需要签字的动作；通过 ≠ 生效',
    permission: 'gov.approval.read'
  },
  {
    label: '代操作',
    path: '/admin/govern/act-as',
    description: '运维代替商户操作；申请与批复两端都在场',
    permission: 'gov.actas.apply'
  },
  {
    label: '配置与公告',
    path: '/admin/govern/config',
    description: '平台级参数与对商户可见的公告',
    permission: 'gov.config.read'
  },
  {
    label: '告警与工单',
    path: '/admin/govern/alerts',
    description: '告警负责叫人，工单负责记下谁在处理',
    permission: 'gov.alert.read'
  },
  {
    label: '任务定义管理',
    path: '/admin/govern/job-definitions',
    description: '定时任务的责任人、处置手册与运行记录',
    permission: 'job.definition.read'
  },
  {
    label: '日志中心',
    path: '/admin/govern/logs',
    description: '谁在什么时候做了什么、结果如何',
    permission: 'gov.audit.log.search'
  },
  {
    label: '统一导出中心',
    path: '/admin/govern/exports',
    description: '超过 5000 行的导出落成后台任务，7 天内有效',
    permission: 'export.task.read'
  }
]

/** 只显示有权限的入口（无权限不出现，不置灰）。 */
const visible = computed(() => ENTRIES.filter((entry) => auth.can(entry.permission)))

function open(path: string): void {
  void router?.push(path)
}
</script>

<template>
  <CrudPage
    title="平台治理"
    description="账号与角色定权限边界，审批定谁签字，配置与公告定对外口径，告警与工单定线上是否还在可控范围。"
  >
    <template #meta>
      <p class="govern__note">
        审批通过只代表「允许执行」，真正落库由业务侧完成并回写结果 —— 通过 ≠ 生效。
      </p>
    </template>

    <div v-if="visible.length === 0" class="govern__empty">
      当前账号没有任何治理模块的访问权限。
    </div>

    <ul v-else class="govern__grid">
      <li v-for="entry in visible" :key="entry.path">
        <button type="button" class="govern__card" @click="open(entry.path)">
          <span class="govern__card-title">{{ entry.label }}</span>
          <span class="govern__card-desc">{{ entry.description }}</span>
        </button>
      </li>
    </ul>

    <template #band>
      <div class="govern-band__item">
        <span class="govern-band__label">审批的两步</span>
        <p class="govern-band__hint">通过只改单据状态；目标对象的变更由下游业务系统执行并回写。</p>
      </div>
      <div class="govern-band__item">
        <span class="govern-band__label">内置角色不可改</span>
        <p class="govern-band__hint">内置角色的权限集属岗位职责，改动会让既有账号静默获得新能力。</p>
      </div>
      <div class="govern-band__item">
        <span class="govern-band__label">代操作必留痕</span>
        <p class="govern-band__hint">代操作需申请与批复两端都在场，且每次代操作记入审计日志。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.govern__note {
  margin: var(--space-2) 0 0;
  color: var(--warn);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.govern__empty {
  padding: var(--space-8);
  color: var(--ink-3);
  font-size: var(--text-body-sm);
  text-align: center;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}

/* 入口网格：每张卡"标题 + 一句话"，点击直达独立页面 */
.govern__grid {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  padding: 0;
  margin: 0;
  list-style: none;
}

.govern__card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: 100%;
  height: 100%;
  padding: var(--space-4);
  font-family: inherit;
  text-align: left;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
  cursor: pointer;
  transition:
    transform var(--dur-base) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-base) var(--ease-out);
}

.govern__card:hover {
  border-color: var(--accent);
  box-shadow: var(--shadow-2);
  transform: translateY(-2px);
}

.govern__card:active {
  transform: translateY(0);
  box-shadow: var(--shadow-1);
}

.govern__card:focus-visible {
  outline: none;
  box-shadow: var(--ring-focus);
}

.govern__card-title {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-section);
  letter-spacing: var(--tracking-tight);
}

.govern__card-desc {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.govern-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.govern-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.govern-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}

@media (prefers-reduced-motion: reduce) {
  .govern__card {
    transition: none;
  }

  .govern__card:hover {
    transform: none;
  }
}
</style>
