<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { describeRequestError } from '@pos-web/shared'
import { PayPageState, PayStatusTag } from '@pos-web/ui'
import { fetchTrialStatus, type TrialStatus } from '@/api/partner-onboard'
import { session } from '@/stores/instance'
import TrialProgress from './trial/TrialProgress.vue'
import TrialConvertPanel from './trial/TrialConvertPanel.vue'

/**
 * P-SP 试用状态与转正（需求 §5.1.1 第⑤⑥步）。
 *
 * 这一页回答三个问题，缺一个服务商就得问客服：
 * 1. 还能用多久（倒计时 + 到期后会发生什么）；
 * 2. 转正还差什么（四项逐条，不用"材料未齐"概括）；
 * 3. 试用期到底能做什么（沙箱 only、不含三项）。
 *
 * 转正后的租户不是"再开一个号"：状态从 TRIAL 变 ACTIVE，交易与结算从零起算。
 * 这层语义在页面上必须写明，否则服务商会拿沙箱的历史数字去对第一张生产结算单。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('sp.trial.read')
const canConvert = auth.can('sp.trial.convert') && !readonly

const status = ref<TrialStatus | null>(null)
const loading = ref(true)
const errorText = ref('')

async function load(): Promise<void> {
  loading.value = true
  errorText.value = ''
  try {
    status.value = await fetchTrialStatus()
  } catch (caught) {
    errorText.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

const state = computed(() => {
  if (!canRead) return 'forbidden'
  if (loading.value) return 'loading'
  if (errorText.value) return 'error'
  if (!status.value) return 'empty'
  return 'ready'
})

onMounted(() => {
  if (canRead) void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">试用状态与转正</h1>
        <p class="page__hint">
          试用期内可以直接用沙箱跑通全链路；转正需<strong>合同、费率确认书、保证金规则、主体尽调</strong>四项齐备，缺一不可。
        </p>
      </div>
      <PayStatusTag v-if="status" kind="tenant" :code="status.status" />
    </header>

    <PayPageState
      v-if="state === 'forbidden'"
      state="forbidden"
      title="没有查看试用状态的权限"
      description="当前账号缺少「试用状态」查看权限，所以这里不显示倒计时与转正进度。这不是数据为空；如需查看，请联系服务商管理员开通该权限。"
    />

    <PayPageState
      v-else-if="state === 'loading'"
      state="loading"
    />

    <PayPageState
      v-else-if="state === 'error'"
      state="error"
      title="试用状态没能读取"
      :description="`可能是因为网络或服务端暂时不可用，与你的操作无关。可先重试；若持续失败，请把下面的排查信息发给客服。${errorText}`"
      @retry="load"
    />

    <PayPageState
      v-else-if="state === 'empty'"
      state="empty"
      title="当前租户不是试用主体"
      description="本页只对处于「试用」或「欠费」状态的租户显示倒计时与转正进度。你当前是正式主体（或尚未开通），因此没有可展示的试用数据；正式主体的合同与保证金见「服务商资料」。"
    />

    <template v-else-if="status">
      <TrialProgress :status="status" />
      <TrialConvertPanel
        :status="status"
        :readonly="readonly"
        :can-convert="canConvert"
        @converted="load"
      />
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
</style>
