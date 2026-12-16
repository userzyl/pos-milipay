<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  PAY_ERROR_KIND_TEXT,
  PAY_EMPTY_SCENARIO_TEXT,
  PayHero,
  PayPageState,
  formatRequestIdHint,
  type PayHeroItem
} from '@pos-web/ui'
import { fetchWorkbench, type WorkbenchSnapshot } from '@/api/workbench'
import ChainRail from './workbench/ChainRail.vue'
import TodoPanel from './workbench/TodoPanel.vue'
import ExceptionPanel from './workbench/ExceptionPanel.vue'
import ChannelSplitPanel from './workbench/ChannelSplitPanel.vue'
import ChannelSuccessRatePanel from './workbench/ChannelSuccessRatePanel.vue'
import TrendPanel from './workbench/TrendPanel.vue'
import SuccessPanel from './workbench/SuccessPanel.vue'
import TodoRingPanel from './workbench/TodoRingPanel.vue'

/**
 * 运营端工作台（对齐需求 §1.4 P0 九节点）。
 *
 * 为什么不是"4 张卡片 + 1 张表"：这个系统 90% 的信息是金额/笔数/状态/时间四元组，
 * 但工作台要回答的**不是**"今天收了多少钱"，而是"九节点现在卡在哪一环、
 * 卡住之后钱和单分别去哪了"。所以四块的分工是：
 *
 * - KPI 磁贴：一句话交代今天的资金面（金额等宽右对齐、无 ¥ 符号、单位降级）；
 * - 九节点链路：**主视图**，从租户开通到通知凭证的顺序即业务顺序，能看出谁拖住了谁；
 * - 我的待办：按权限裁剪（H4），给出"我现在该去做什么"；
 * - 最近异常：处理中排最前（§8.1：只看成功率会被未知态掩盖真实问题）。
 *
 * 数据一次取齐（`/v1/admin/workbench`），聚合在服务端完成——页面不做求和与比例换算。
 */
const router = useRouter()

const snapshot = ref<WorkbenchSnapshot | null>(null)
const status = ref<'loading' | 'ready' | 'empty' | 'error'>('loading')
const errorMessage = ref('')

/** 磁贴：只展示服务端已格式化的值，组件与页面都不换算（H2）。 */
const hero = computed<readonly PayHeroItem[]>(() => {
  const kpi = snapshot.value?.kpi ?? []
  return kpi.map((item) => ({
    label: item.label,
    value: item.value,
    unit: item.unit,
    hint: item.hint,
    tone: item.tone
  }))
})

const generatedAt = computed(() => {
  const raw = snapshot.value?.generated_at
  if (!raw) return ''
  // 只做时区呈现，不做计算；失败时退回原串，不吞掉服务端给的值。
  const date = new Date(raw)
  if (Number.isNaN(date.getTime())) return raw
  return new Intl.DateTimeFormat('zh-CN', {
    dateStyle: 'medium',
    timeStyle: 'medium',
    timeZone: 'Asia/Shanghai'
  }).format(date)
})

function errorText(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : undefined
    return `${caught.message}。${formatRequestIdHint(requestId)}`
  }
  return `${PAY_ERROR_KIND_TEXT.ER_03}。${formatRequestIdHint(undefined)}`
}

async function load(): Promise<void> {
  status.value = 'loading'
  errorMessage.value = ''
  try {
    const data = await fetchWorkbench()
    snapshot.value = data
    status.value = data.kpi.length === 0 && data.chain.length === 0 ? 'empty' : 'ready'
  } catch (caught) {
    snapshot.value = null
    errorMessage.value = errorText(caught)
    status.value = 'error'
  }
}

async function openPath(path: string): Promise<void> {
  await router.push(path)
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page wb">
    <header class="wb__header">
      <div>
        <h1 class="page__title">工作台</h1>
        <p class="page__hint">
          九节点主链路的当前状态：先看哪一环卡住，再看该环节该谁处置。
          <span v-if="generatedAt" class="wb__stamp tabular">数据时间 {{ generatedAt }}</span>
        </p>
      </div>
      <button type="button" class="wb__refresh" :disabled="status === 'loading'" @click="load">
        {{ status === 'loading' ? '刷新中' : '刷新' }}
      </button>
    </header>

    <PayPageState
      v-if="status === 'loading'"
      state="loading"
      title="加载中"
      description="正在汇总九个节点、待办与最近异常。"
    />

    <PayPageState
      v-else-if="status === 'error'"
      state="error"
      :title="PAY_ERROR_KIND_TEXT.ER_03"
      :description="errorMessage"
      @retry="load"
    />

    <PayPageState
      v-else-if="status === 'empty'"
      state="empty"
      :title="PAY_EMPTY_SCENARIO_TEXT['E-10'].replace('{对象}', '工作台指标')"
      description="汇总任务在每日 00:05 生成当日指标；当前还没有任何节点数据。可先到渠道与号源页确认是否已建档。"
      art
    />

    <template v-else>
      <PayHero :items="hero" label="今日资金面" />

      <div class="wb__charts">
        <TrendPanel :trend="snapshot?.trend" />
        <SuccessPanel :success="snapshot?.success" />
      </div>

      <div class="wb__charts">
        <ChannelSuccessRatePanel :items="snapshot?.channel_split ?? []" />
        <TodoRingPanel :todos="snapshot?.todos ?? []" />
      </div>

      <div class="wb__grid">
        <ChainRail :nodes="snapshot?.chain ?? []" @open="openPath" />
        <div class="wb__side">
          <TodoPanel :todos="snapshot?.todos ?? []" @open="openPath" />
          <ChannelSplitPanel :items="snapshot?.channel_split ?? []" />
        </div>
      </div>

      <ExceptionPanel :exceptions="snapshot?.exceptions ?? []" @open="openPath" />
    </template>
  </section>
</template>

<style scoped>
.wb__header {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: var(--space-4);
}

.wb__stamp {
  margin-left: var(--space-2);
  color: var(--ink-4);
  font-size: var(--text-label-sm);
}

/* 次按钮：刷新不是主操作，一屏最多 1 个主按钮（A12） */
.wb__refresh {
  flex: 0 0 auto;
  height: 32px;
  padding: 0 var(--space-3);
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  box-shadow: var(--shadow-1);
  cursor: pointer;
  transition:
    color var(--dur-1) var(--ease-out),
    border-color var(--dur-1) var(--ease-out);
}

.wb__refresh:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

.wb__refresh:hover:not(:disabled) {
  color: var(--accent);
  border-color: var(--accent);
}

/* 主视图：左侧链路占 1.7 份、右侧待办与渠道分布占 1 份 —— 链路是主体，其余是配角 */
.wb__grid {
  display: grid;
  gap: var(--space-4);
  grid-template-columns: minmax(0, 1.7fr) minmax(0, 1fr);
  margin-bottom: var(--space-4);
}

/* 图表区：趋势占 1.7 份，成功率占 1 份，与下方网格同栏宽对齐 */
.wb__charts {
  display: grid;
  gap: var(--space-4);
  grid-template-columns: minmax(0, 1.7fr) minmax(0, 1fr);
  margin-bottom: var(--space-4);
}

.wb__side {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  min-width: 0;
}

@media (width <= 1200px) {
  .wb__grid,
  .wb__charts {
    grid-template-columns: minmax(0, 1fr);
  }

  .wb__header {
    flex-direction: column;
  }
}
</style>
