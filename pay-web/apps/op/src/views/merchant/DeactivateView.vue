<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayPageState } from '@pos-web/ui'
import {
  DEACTIVATE_STEP_META,
  advanceDeactivate,
  approveDeactivate,
  evaluateExecuteGates,
  fetchDeactivateDetail,
  fetchDeactivateOrders,
  fetchInTransitItems,
  type DeactivateDetail,
  type DeactivateOrder,
  type InTransitItem
} from '@/api/deactivate'
import { session } from '@/stores/instance'
import DeactivateChain from './deactivate/DeactivateChain.vue'
import DeactivateList from './deactivate/DeactivateList.vue'
import DeactivateTransit from './deactivate/DeactivateTransit.vue'
import DeactivateGates from './deactivate/DeactivateGates.vue'
import DeactivateAbilities from './deactivate/DeactivateAbilities.vue'

/**
 * P-OP-26 停用作业链（需求 §5.5、§6.13.2，AUD-18）。
 *
 * 页面壳只做：取列表与详情、推进/审批两个动作、以及在层间传递状态。
 * 四块内容各自独立成组件（列表 / 六步链 / 在途确认 / 审批闸门 / 保留能力），
 * 因为它们回答的是四个不同问题，混在一起必然超长且互相牵制。
 *
 * 三条不可让步的规则（由子组件承担具体呈现）：
 * 1. **六步链不可跳步**；
 * 2. **在途必须逐笔确认**才能审批——不是整体勾选；
 * 3. **停用后四项能力仍可用**。
 *
 * 还有一条：**审批通过才改状态**，审批中主体状态与交易能力都不变。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canPage = auth.can('merchant.deactivate.list')
const canAdvance = auth.can('merchant.deactivate.advance') && !readonly
const canApprove = auth.can('merchant.deactivate.approve') && !readonly

const filters = reactive({ status: '', subject_type: '', keyword: '' })
const rows = ref<readonly DeactivateOrder[]>([])
const total = ref(0)
const loading = ref(false)
const errorMessage = ref('')
const notice = ref('')

const selectedNo = ref('')
const detail = ref<DeactivateDetail | null>(null)
const items = ref<readonly InTransitItem[]>([])
const confirmedSet = ref<ReadonlySet<string>>(new Set())
const handoverDone = ref(false)
const busy = ref(false)

const gates = computed(() =>
  evaluateExecuteGates({
    currentStep: detail.value?.current_step ?? 0,
    inTransitItems: items.value.map((item) => ({
      ...item,
      confirmed: confirmedSet.value.has(item.item_no)
    })),
    handoverDone: handoverDone.value
  })
)

const blocked = computed(() => gates.value.some((gate) => !gate.passed))

async function load(): Promise<void> {
  if (!canPage) return
  loading.value = true
  errorMessage.value = ''
  try {
    const result = await fetchDeactivateOrders({
      status: filters.status || undefined,
      subject_type: filters.subject_type || undefined,
      keyword: filters.keyword || undefined,
      page: 1,
      page_size: 50
    })
    rows.value = result.list
    total.value = result.total
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

/** 打开一张停用单：详情 + 在途清单一起取，避免两次往返之间状态不一致。 */
async function openOrder(row: Record<string, unknown>): Promise<void> {
  const orderNo = String(row['order_no'] ?? '')
  if (!orderNo) return
  selectedNo.value = orderNo
  busy.value = true
  errorMessage.value = ''
  notice.value = ''
  try {
    const [head, transit] = await Promise.all([
      fetchDeactivateDetail(orderNo),
      fetchInTransitItems(orderNo)
    ])
    detail.value = head
    items.value = transit
    // 已确认项从服务端回填：刷新页面不应丢掉已做的确认。
    confirmedSet.value = new Set(
      transit.filter((item) => item.confirmed).map((item) => item.item_no)
    )
    handoverDone.value = false
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

function toggleConfirm(itemNo: string): void {
  const next = new Set(confirmedSet.value)
  if (next.has(itemNo)) next.delete(itemNo)
  else next.add(itemNo)
  confirmedSet.value = next
}

async function advance(): Promise<void> {
  const target = detail.value
  if (!target) return
  const nextStep = DEACTIVATE_STEP_META[target.current_step]
  if (!nextStep) {
    notice.value = '已是最后一步，无法继续推进。'
    return
  }
  if (
    !window.confirm(
      `确认将停用单 ${target.order_no} 从第 ${target.current_step} 步推进到第 ${nextStep.no} 步「${nextStep.label}」？六步链不可跳步，也不可回退。`
    )
  ) {
    return
  }
  busy.value = true
  errorMessage.value = ''
  try {
    await advanceDeactivate(
      { order_no: target.order_no, target_step: nextStep.code, note: '' },
      createIdempotencyKey()
    )
    notice.value = `已推进到「${nextStep.label}」。`
    await openOrder({ order_no: target.order_no })
    await load()
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

async function decide(decision: 'APPROVE' | 'REJECT'): Promise<void> {
  const target = detail.value
  if (!target) return
  const label = decision === 'APPROVE' ? '审批通过并执行停用' : '驳回'
  if (
    !window.confirm(
      decision === 'APPROVE'
        ? `确认${label}？\n\n主体 ${target.subject_name} 将被停用：\n· 禁止新交易、新进件、新号源、新应用、配置变更\n· 保留退款、对账、查询、结算四项能力\n\n执行后不可自行撤销。`
        : `确认驳回 ${target.order_no}？驳回后申请人需重新发起，在途确认记录不保留。`
    )
  ) {
    return
  }
  busy.value = true
  errorMessage.value = ''
  try {
    await approveDeactivate(
      { order_no: target.order_no, decision, comment: decision === 'APPROVE' ? '闸门全部通过' : '闸门未通过' },
      createIdempotencyKey()
    )
    notice.value = decision === 'APPROVE' ? '已执行停用。四项能力仍可用。' : '已驳回。'
    await load()
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

function onReset(): void {
  filters.status = ''
  filters.subject_type = ''
  filters.keyword = ''
  void load()
}

function onFiltersChange(value: { status: string; subject_type: string; keyword: string }): void {
  Object.assign(filters, value)
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">停用作业链</h1>
        <p class="page__hint">
          六步顺序不可调换；在途不必清零但<strong>必须逐笔确认</strong>；<strong>审批通过才改状态</strong>。
          停用只停新增，退款 / 对账 / 查询 / 结算四项仍可用。
        </p>
      </div>
    </header>

    <PayPageState
      v-if="!canPage"
      state="forbidden"
      title="没有查看停用作业链的权限"
      description="当前账号缺少「停用单读取」权限。停用涉及主体级交易能力变更，仅平台合规岗与对应服务商运营可查；如需发起停用，请联系平台合规岗。"
    />

    <template v-else>
      <DeactivateList
        :rows="rows"
        :total="total"
        :loading="loading"
        :error-text="errorMessage"
        :selected-no="selectedNo"
        :filters="filters"
        @update:filters="onFiltersChange"
        @search="load"
        @reset="onReset"
        @open="openOrder"
      />

      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

      <PayPageState
        v-if="!selectedNo"
        state="empty"
        title="请先在上方选择一张停用单"
        description="停用按单据推进：需要先定位到具体单号，才能核对它的六步进度、在途清单与承接人，并给出可否审批的结论。"
      />

      <PayPageState
        v-else-if="busy && !detail"
        state="loading"
        title="加载中"
        description="正在读取停用单详情、六步进度与在途清单。"
      />

      <template v-else-if="detail">
        <DeactivateChain :detail="detail" />

        <DeactivateTransit
          :items="items"
          :confirmed-set="confirmedSet"
          :readonly="readonly"
          :pending="detail.status === 'PENDING'"
          :handover-done="handoverDone"
          @toggle="toggleConfirm"
          @update:handover-done="handoverDone = $event"
        />

        <DeactivateGates
          :gates="gates"
          :blocked="blocked"
          :busy="busy"
          :pending="detail.status === 'PENDING'"
          :can-advance="canAdvance"
          :can-approve="canApprove"
          :action-errors="errorMessage ? [errorMessage] : []"
          @advance="advance"
          @decide="decide"
        />

        <DeactivateAbilities />
      </template>
    </template>
  </section>
</template>

<style scoped>
/* 页头与卡片骨架已在 global.css / 子组件内定义，此处只保留主视图独有的强调样式。 */
.page__header strong {
  color: var(--ink-2);
  font-weight: 600;
}

/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
