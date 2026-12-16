<script setup lang="ts">
import { computed, ref } from 'vue'
import { PayPageState, PayStatusTag, PAY_EMPTY_SCENARIO_TEXT } from '@pos-web/ui'
import { prerequisiteGaps, type SpOnboardResult } from '@/api/sp-onboard'
import { session } from '@/stores/instance'
import OnboardStepBar from './onboard/OnboardStepBar.vue'
import OnboardSubmitForm from './onboard/OnboardSubmitForm.vue'
import OnboardReviewPanel from './onboard/OnboardReviewPanel.vue'
import OnboardAssignPanel from './onboard/OnboardAssignPanel.vue'
import OnboardPrereqPanel from './onboard/OnboardPrereqPanel.vue'
import OnboardActivatePanel from './onboard/OnboardActivatePanel.vue'
import { ONBOARD_STEPS } from './onboard/onboard-steps'

/**
 * P-OP-02b 服务商入驻 · 平台侧（需求 §5.1 A 商务开通）。
 *
 * 这一页补的是**写操作**：`/admin/sp` 在此之前只有 list/detail/review，
 * 商务跟进完一家服务商后，系统里**没有任何入口能建号**。
 *
 * 页面按 §5.1 A 路径推进（建号与审核同属第二步的产出）：
 * 提交资质 → 审核主体 → 建号 → 分配渠道号源 → 签约+费率+保证金 → 置启用。
 *
 * 三条不可让步的纪律：
 * 1. **前置三件是硬门**：缺口逐项点名（`prerequisiteGaps()`），不写"前置未齐"；
 * 2. **建号 ≠ 可用**：建号后停在 `PENDING`，缺前置时用 `capability_note` 明说"可登录但不能代客进件"；
 * 3. **启用成功要给出确定性**："现在可以代客进件了"——不给这句话，商务会继续追问。
 *
 * 组件拆分：五个面板各自一文件（H5 ≤300 行），本页只做编排与状态持有。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canCreate = auth.can('sp.profile.create')

type StepKey = 'submit' | 'review' | 'assign' | 'prereq' | 'activate'

/** 当前已建号的服务商；`null` 表示还没提交资质。 */
const current = ref<SpOnboardResult | null>(null)
const step = ref<StepKey>('submit')
const notice = ref('')

const assignedChannels = ref(0)
const assignedSources = ref(0)
const reviewApproved = ref(false)

const rejected = computed(() => current.value?.status === 'REJECTED')
const activated = computed(() => current.value?.status === 'ACTIVE')
const gaps = computed(() => (current.value ? prerequisiteGaps(current.value.prerequisites) : []))

const admissionCode = computed(() => {
  if (rejected.value) return 'REJECTED'
  return reviewApproved.value ? 'APPROVED' : 'PENDING'
})

function onSubmitDone(result: SpOnboardResult): void {
  current.value = result
  step.value = 'review'
  notice.value =
    `已建号 ${result.sp_no}（租户 ${result.tenant_id}），当前状态「待审核」。` +
    '下一步：审核主体真实性与经营范围。'
}

function onReviewDone(result: SpOnboardResult): void {
  current.value = result
  if (result.status === 'REJECTED') {
    reviewApproved.value = false
    notice.value = '已驳回。驳回意见已留档，服务商可补件后重新提交。'
    return
  }
  reviewApproved.value = true
  step.value = 'assign'
  notice.value = '主体审核已通过。下一步：分配可用渠道与号源。'
}

function onAssignDone(channelCount: number, sourceCount: number): void {
  assignedChannels.value = channelCount
  assignedSources.value = sourceCount
  step.value = 'prereq'
  notice.value =
    `已分配 ${channelCount} 个渠道、${sourceCount} 个号源。` +
    (sourceCount === 0 ? '号源为 0 时还不能代客进件，请补充分配。' : '') +
    '下一步：录入合同、费率确认书与保证金规则。'
}

function onPrereqDone(result: SpOnboardResult): void {
  current.value = result
  const remain = prerequisiteGaps(result.prerequisites)
  if (remain.length === 0) {
    step.value = 'activate'
    notice.value = '前置三件已齐备。下一步：置启用。'
    return
  }
  notice.value = `已保存。仍缺：${remain.join('、')}。补齐后才能置启用。`
}

function onActivateDone(result: SpOnboardResult): void {
  current.value = result
  notice.value = '已置启用。现在可以代客进件了。'
}

function restart(): void {
  current.value = null
  step.value = 'submit'
  notice.value = ''
  reviewApproved.value = false
  assignedChannels.value = 0
  assignedSources.value = 0
}
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <div>
        <h1 class="page__title">服务商入驻</h1>
        <p class="page__hint">
          A 商务开通：
          <strong>提交资质 → 审核主体 → 建号 → 分配渠道号源 → 签约与保证金 → 置启用</strong>。
          建号只是建好档案，前置三件不齐时服务商可登录但<strong>不能代客进件</strong>。
        </p>
      </div>
      <button v-if="current" type="button" class="page__restart" @click="restart">
        再建一家
      </button>
    </header>

    <PayPageState
      v-if="!canCreate"
      state="forbidden"
      title="没有服务商开通的权限"
      description="当前账号缺少「服务商开通」权限。开通会创建新租户并授予数据域，因此只授予平台商务岗；如需开通，请联系平台商务负责人提交申请。"
    />

    <template v-else>
      <OnboardStepBar :steps="ONBOARD_STEPS" :current="step" />

      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

      <section v-if="step === 'submit' || !current" class="block">
        <h2 class="block__title">① 提交企业资质</h2>
        <OnboardSubmitForm @done="onSubmitDone" />
      </section>

      <section v-if="current && step === 'review'" class="block">
        <h2 class="block__title">
          ② 审核主体
          <PayStatusTag kind="tenantAdmission" :code="admissionCode" />
        </h2>
        <OnboardReviewPanel
          :sp-no="current.sp_no"
          :sp-name="current.sp_name"
          :reviewed="reviewApproved && !rejected"
          :readonly="readonly"
          @done="onReviewDone"
        />
        <PayPageState
          v-if="rejected"
          state="empty"
          surface="plain"
          :title="PAY_EMPTY_SCENARIO_TEXT['E-04']"
          description="该主体已被驳回，审核流程到此结束。驳回意见已留档；服务商补件后需重新提交资质，本轮不会自动恢复。"
        />
      </section>

      <section v-if="current && step === 'assign' && !rejected" class="block">
        <h2 class="block__title">③ 分配可用渠道与号源</h2>
        <OnboardAssignPanel
          :key="`assign-${current.sp_no}`"
          :sp-no="current.sp_no"
          :assigned="assignedChannels > 0"
          :channel-count="assignedChannels"
          :source-count="assignedSources"
          :readonly="readonly"
          @done="onAssignDone"
        />
      </section>

      <section v-if="current && step === 'prereq' && !rejected" class="block">
        <h2 class="block__title">④ 开通前置三件：合同 / 费率确认书 / 保证金规则</h2>
        <OnboardPrereqPanel
          :key="`prereq-${current.sp_no}`"
          :sp-no="current.sp_no"
          :value="current.prerequisites"
          :readonly="readonly"
          @done="onPrereqDone"
        />
      </section>

      <!--
        「置启用」在**前置未齐时也必须可见**（步骤 ④ 之后即渲染），
        只是按钮禁用并逐项列出缺口。
        反例（已实测踩到）：只在 step === 'activate' 时渲染，结果前置未齐时按钮
        压根不存在，商务看不到"还差什么才能启用"，只看到一个没有终点的流程。
        H4 的"只做减法"针对**权限**，不针对"条件未满足"——后者必须给出原因。
      -->
      <section
        v-if="current && (step === 'prereq' || step === 'activate') && !rejected"
        class="block"
      >
        <h2 class="block__title">⑤ 置启用</h2>
        <OnboardActivatePanel
          :sp-no="current.sp_no"
          :prerequisites="current.prerequisites"
          :channel-count="assignedChannels"
          :activated="activated"
          :readonly="readonly"
          @done="onActivateDone"
        />
      </section>

      <section v-if="current" class="block">
        <h2 class="block__title">当前能力边界</h2>
        <p class="block__capability">{{ current.capability_note }}</p>
        <p v-if="gaps.length > 0" class="block__gaps">
          还缺：<strong>{{ gaps.join('、') }}</strong>
        </p>
      </section>
    </template>
  </section>
</template>

<style scoped>
.page__header {
  display: flex;
  gap: var(--space-4);
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: var(--space-4);
}

.page__restart {
  flex: 0 0 auto;
  height: 30px;
  padding: 0 14px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.page__restart:hover {
  color: var(--accent);
  border-color: var(--accent);
}

.block {
  padding: 16px 18px 18px;
  margin-bottom: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.block__title {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  margin: 0 0 var(--space-3);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.block__capability {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
}

.block__gaps {
  margin: var(--space-2) 0 0;
  color: var(--warn);
  font-size: var(--text-label);
  line-height: 1.6;
}

/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
