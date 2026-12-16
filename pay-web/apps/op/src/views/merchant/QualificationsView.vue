<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayPageState, PayStatStrip, type PayStatItem } from '@pos-web/ui'
import {
  approveQualification,
  daysToExpire,
  evaluateCategoryGates,
  fetchQualifications,
  rejectQualification,
  type QualificationRow
} from '@/api/qualification'
import { session } from '@/stores/instance'
import QualificationGates from './qualification/QualificationGates.vue'
import QualificationTable from './qualification/QualificationTable.vue'

/**
 * P-OP-25 商户资质台账（需求 §6.12）。
 *
 * 三条规则决定这一页的形状：
 * 1. **类目 ↔ 必备资质联动**：不是"有证就行"，而是"这个类目必须有这几张证"；
 * 2. **到期限制新增**：过期资质是硬阻断新增类目交易，不是一句提示；
 * 3. **版本留存**：每次变更生成新版本，旧版仍可查（合规要能还原当时提交了什么）。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead =
  auth.can('merchant.qualification.read') || auth.can('merchant.kyc.read')
const canReview =
  (auth.can('merchant.qualification.write') || auth.can('merchant.kyc.review')) && !readonly

const rows = ref<readonly QualificationRow[]>([])
const loading = ref(false)
const errorMessage = ref('')
const notice = ref('')
const busy = ref(false)
const filters = reactive({ status: '', keyword: '' })

/** 资质类型 code → 中文。用 meta 数组建映射，避免再维护第二份字典。 */
const gates = computed(() => evaluateCategoryGates(rows.value))

const stats = computed<readonly PayStatItem[]>(() => {
  const expired = rows.value.filter((row) => row.status === 'EXPIRED').length
  const soon = rows.value.filter((row) => {
    const days = daysToExpire(row.valid_to)
    return days !== null && days >= 0 && days <= 30
  }).length
  const openable = gates.value.filter((gate) => gate.openable).length
  return [
    {
      label: '资质记录',
      value: String(rows.value.length),
      unit: '条',
      hint: '每次变更生成新版本，旧版仍可查'
    },
    {
      label: '已过期',
      value: String(expired),
      unit: '条',
      tone: expired > 0 ? ('down' as const) : ('neutral' as const),
      hint: '过期资质限制新增交易；退款、查询、对账、结算不受影响'
    },
    {
      label: '30 天内到期',
      value: String(soon),
      unit: '条',
      tone: soon > 0 ? ('warn' as const) : ('neutral' as const),
      hint: '需提前续期，避免影响类目交易'
    },
    {
      label: '可开通类目',
      value: String(openable),
      unit: '个',
      hint: '必备资质齐备且未过期才可开通'
    }
  ]
})

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  errorMessage.value = ''
  try {
    rows.value = await fetchQualifications({
      status: filters.status || undefined,
      keyword: filters.keyword || undefined
    })
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

async function onReview(payload: { row: QualificationRow; decision: 'APPROVE' | 'REJECT' }): Promise<void> {
  const { row, decision } = payload
  if (!canReview) return
  const label = decision === 'APPROVE' ? '通过' : '驳回'
  const hint =
    decision === 'APPROVE'
      ? ''
      : '\n驳回需说明原因，商户需按原因重新提交，旧版本仍留存可查。'
  if (!window.confirm(`确认${label}「${row.mch_name}」的${row.qual_name ?? row.qual_type}？${hint}`)) {
    return
  }
  busy.value = true
  errorMessage.value = ''
  notice.value = ''
  try {
    if (decision === 'APPROVE') {
      await approveQualification(row.qual_no, createIdempotencyKey())
    } else {
      await rejectQualification(row.qual_no, '资料不清晰或已过期', createIdempotencyKey())
    }
    notice.value = `已${label}「${row.mch_name}」的资质，生成新版本可查。`
    await load()
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

function onReset(): void {
  filters.status = ''
  filters.keyword = ''
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <h1 class="page__title">商户资质台账</h1>
      <p class="page__hint">
        类目与必备资质联动：不是有证就行，而是该<strong>类目</strong>必须有对应的证。
        过期资质<strong>限制新增交易</strong>（退款、查询、对账、结算不受影响）；每次变更留存版本，旧版仍可查。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      title="没有查看资质台账的权限"
      description="当前账号缺少「资质读取」权限。资质含证照影像与证号，仅平台合规岗与对应服务商运营可查。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="资质概览" />

      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>
      <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>

      <div class="toolbar">
        <label class="field">
          <span>状态</span>
          <select v-model="filters.status" @change="load">
            <option value="">全部状态</option>
            <option value="VALID">有效</option>
            <option value="EXPIRING">即将到期</option>
            <option value="EXPIRED">已过期</option>
            <option value="PENDING_REVIEW">待审核</option>
            <option value="REJECTED">已驳回</option>
          </select>
        </label>
        <label class="field">
          <span>关键字（商户 / 证号）</span>
          <input v-model="filters.keyword" placeholder="支持商户名与证号" @keyup.enter="load" />
        </label>
        <div class="toolbar__actions">
          <button type="button" class="button is-ghost" @click="onReset">重置</button>
        </div>
      </div>

      <QualificationTable
        :rows="rows"
        :loading="loading"
        :error-text="errorMessage"
        :busy="busy"
        :can-review="canReview"
        @retry="load"
        @review="onReview"
      />

      <QualificationGates :gates="gates" />
    </template>
  </section>
</template>

<style scoped>
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: end;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.toolbar__actions {
  display: flex;
  gap: var(--space-2);
}

/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
