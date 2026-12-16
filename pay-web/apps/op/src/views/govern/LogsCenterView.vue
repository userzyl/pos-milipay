<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { CrudPage } from '@pos-web/ui'
import { session } from '@/stores/instance'

/**
 * P-OP-27 日志中心（总览页）。
 *
 * 原实现是「13 个页签一个 URL」。用户裁决「页内页签全部删除，功能只从侧栏进」后，
 * 13 类日志各自成为独立页面（`views/govern/logs/<类>/`），各有独立 URL 与权限判定。
 *
 * 本页保留为 P-OP-27 的落点（`meta.pageId` 需要它），作用是：
 *   1. 给"我要查日志"一个总览入口，说清 13 类各自回答什么问题；
 *   2. 让"该查哪一类"这个判断本身有位置——这是原来 13 个页签做不到的
 *      （13 个平铺的页签名不解释自己记录什么）。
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
    label: '操作日志',
    path: '/admin/govern/logs/op',
    description: '谁在什么时候做了什么、结果如何。只增不改不删，写库带哈希链。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '登录日志',
    path: '/admin/govern/logs/login',
    description: '谁从哪个 IP、用什么方式登录或退出。异常登录靠它发现。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '接口调用',
    path: '/admin/govern/logs/api',
    description: '平台对外接口的调用记录。排查"商户说调不通"时先看这里。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '访问与鉴权',
    path: '/admin/govern/logs/access',
    description: '每一次访问是否被鉴权拦下、为什么。安全审计的入口。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '路由决策',
    path: '/admin/govern/logs/route-decision',
    description: '每笔交易走到哪个号源、为什么。路由争议时唯一的证据。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '代为操作',
    path: '/admin/govern/logs/act-as',
    description: '运维代商户操作的全过程。必须可追溯到被代操作人。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '视角切换',
    path: '/admin/govern/logs/view-as',
    description: '只读视角切换全程留痕。谁看了谁的数据，这里可查。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '导出审计',
    path: '/admin/govern/logs/export',
    description: '谁导出了什么、多少行、用了几次。数据外流的第一道追溯。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '渠道交互',
    path: '/admin/govern/logs/channel',
    description: '与上游渠道的原始报文交互。渠道说"没收到"时用它对齐。',
    permission: 'gov.audit.log.channelread'
  },
  {
    label: '回调记录',
    path: '/admin/govern/logs/callback',
    description: '渠道回调的每一次投递与重试。支付结果靠它确认。',
    permission: 'gov.audit.log.channelread'
  },
  {
    label: '查单记录',
    path: '/admin/govern/logs/query',
    description: '主动查单的全过程。异常池里的交易靠它拿到真实结果。',
    permission: 'gov.audit.log.channelread'
  },
  {
    label: '任务执行',
    path: '/admin/govern/logs/job',
    description: '定时任务的每次执行与结果。任务"没跑"时先看这里。',
    permission: 'gov.audit.log.search'
  },
  {
    label: '资金操作',
    path: '/admin/govern/logs/fund',
    description: '每一笔资金动作的完整链路。对账不平时的第一现场。',
    permission: 'gov.audit.log.search'
  },
]

/** 只显示有权限的类别（无权限不出现，不置灰）。 */
const visible = computed(() => ENTRIES.filter((entry) => auth.can(entry.permission)))

function open(path: string): void {
  void router?.push(path)
}
</script>

<template>
  <CrudPage
    title="日志中心"
    description="13 类日志各自独立成页，从侧栏「平台治理 → 审计与导出」进入。日志只增不改不删，写库带哈希链。"
  >
    <template #meta>
      <p class="logs__note">
        13 类共用同一套检索条件（关键字 / 业务单号 / traceId / 时间区间），
        但各自回答不同问题 —— 先判断"我要查什么"，再进对应页面。
      </p>
    </template>

    <div v-if="visible.length === 0" class="logs__empty">
      当前账号没有日志检索权限。日志含跨租户数据，仅授权岗位可查；如需排查请提交工单。
    </div>

    <ul v-else class="logs__grid">
      <li v-for="entry in visible" :key="entry.path">
        <button type="button" class="logs__card" @click="open(entry.path)">
          <span class="logs__card-title">{{ entry.label }}</span>
          <span class="logs__card-desc">{{ entry.description }}</span>
        </button>
      </li>
    </ul>

    <template #band>
      <div class="logs-band__item">
        <span class="logs-band__label">只增不改不删</span>
        <p class="logs-band__hint">
          操作日志写库带哈希链（前一条哈希 + 本条内容）。「校验哈希链」可确认日志未被直接改库。
        </p>
      </div>
      <div class="logs-band__item">
        <span class="logs-band__label">停用期间仍可查</span>
        <p class="logs-band__hint">
          商户与服务商停用、欠费停机期间日志仍可查——这是申诉与审计的前提。
        </p>
      </div>
      <div class="logs-band__item">
        <span class="logs-band__label">导出走统一契约</span>
        <p class="logs-band__hint">
          超过 5000 行会转后台任务，文件 7 天内有效，下载次数与操作人记入导出审计。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.logs__note {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.logs__empty {
  padding: var(--space-8);
  color: var(--ink-3);
  font-size: var(--text-body-sm);
  text-align: center;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}

.logs__grid {
  display: grid;
  gap: var(--space-3);
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  padding: 0;
  margin: 0;
  list-style: none;
}

.logs__card {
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

.logs__card:hover {
  border-color: var(--accent);
  box-shadow: var(--shadow-2);
  transform: translateY(-2px);
}

.logs__card:active {
  transform: translateY(0);
  box-shadow: var(--shadow-1);
}

.logs__card:focus-visible {
  outline: none;
  box-shadow: var(--ring-focus);
}

.logs__card-title {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-section);
  letter-spacing: var(--tracking-tight);
}

.logs__card-desc {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.logs-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.logs-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.logs-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}

@media (prefers-reduced-motion: reduce) {
  .logs__card {
    transition: none;
  }

  .logs__card:hover {
    transform: none;
  }
}
</style>
