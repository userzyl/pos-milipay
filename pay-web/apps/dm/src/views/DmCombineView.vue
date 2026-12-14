<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { createIdempotencyKey } from '@pos-web/shared'
import { PayPageState } from '@pos-web/ui'
import { fetchDmCombine, setDmCombine, type DmCombinePrecondition, type DmCombineResult } from '@/api/dm'
import { session } from '@/stores/instance'

/**
 * P-DM-08 合单能力（需求 §7）。
 *
 * 合单是直连商户独有能力（间连商户没有）。开启前必须过**四项前置**：
 * 协议、渠道、风控、独立结算——任一未过即拒绝，不能"先开再说"。
 *
 * 预授权是 `[预留]`，本期不做，因此页面**不出现**预授权开关（不能点了报错）。
 */
const auth = session().auth
const canRead = auth.can('dm.profile.read')
const canWrite = auth.can('dm.profile.update') && auth.readonly !== true

const combine = ref<DmCombineResult | null>(null)
const preconditions = ref<readonly DmCombinePrecondition[]>([])
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const notice = ref('')

const enabled = computed(() => combine.value?.enabled === true)

/**
 * 四项前置是否全部满足。
 *
 * `every` 对空数组返回 `true`——这是个陷阱：前置列表还没拉到（初始为空）时
 * 会被误判为"全部通过"，从而让用户点了开启才被接口拒绝。
 * 所以空数组必须显式判为"未通过"。
 */
const allPassed = computed(
  () => preconditions.value.length > 0 && preconditions.value.every((item) => item.passed)
)

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  error.value = ''
  try {
    // 前置校验随页面一起加载：让用户在点"开启"之前就看见缺什么，
    // 而不是点了才被拒（需求 §7 的"四项前置"应当是可预见的）。
    const check = await fetchDmCombine()
    combine.value = check
    preconditions.value = check.preconditions
  } catch (caught) {
    error.value = errorOf(caught)
  } finally {
    loading.value = false
  }
}

async function toggle(next: boolean): Promise<void> {
  if (!canWrite) return
  if (next && !allPassed.value) {
    error.value = '四项前置未全部满足，不能开启合单。'
    return
  }
  const action = next ? '开启' : '关闭'
  if (!window.confirm(`确认${action}合单能力？${next ? '开启后同一笔交易可合并多个子单结算。' : '关闭后新交易不再支持合单，已合单的交易不受影响。'}`)) {
    return
  }
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    const result = await setDmCombine(next, createIdempotencyKey())
    preconditions.value = result.preconditions
    notice.value = `合单能力已${action}。`
    await load()
  } catch (caught) {
    error.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <h1 class="page__title">合单能力</h1>
      <p class="page__hint">
        合单是直连商户独有能力。开启前必须过四项前置：渠道协议已签、渠道支持合单、风控无限制新增、独立结算已配置。
        预授权为本期预留能力，此处不显示开关。
      </p>
    </header>

    <PayPageState v-if="!canRead" state="forbidden" description="当前账号没有查看合单配置的权限，所以这里不显示合单开关。这不是没有能力，请联系直连管理员开通权限。" />
    <PayPageState v-else-if="loading" state="loading" />
    <PayPageState v-else-if="error && !combine" state="error" :description="error" @retry="load" />

    <template v-else-if="combine">
      <section class="block">
        <div class="switch-row">
          <div>
            <strong class="switch-row__title">合单能力</strong>
            <p class="switch-row__hint">
              当前状态：<span :class="enabled ? 'on' : 'off'">{{ enabled ? '已开启' : '未开启' }}</span>
            </p>
          </div>
          <button
            v-if="canWrite"
            type="button"
            class="primary"
            :disabled="busy || (enabled === false && !allPassed)"
            @click="toggle(!enabled)"
          >
            {{ busy ? '处理中…' : enabled ? '关闭合单' : '开启合单' }}
          </button>
          <span v-else class="readonly-hint">只读：当前会话无写权限</span>
        </div>

        <p v-if="notice" class="success" role="status">{{ notice }}</p>
        <p v-if="error" class="alert" role="alert">{{ error }}</p>
      </section>

      <section v-if="preconditions.length > 0" class="block">
        <h2 class="block__title">四项前置校验</h2>
        <ul class="pre">
          <li v-for="item in preconditions" :key="item.key" class="pre__item" :class="item.passed ? 'is-ok' : 'is-bad'">
            <span class="pre__mark" aria-hidden="true">{{ item.passed ? '✓' : '✕' }}</span>
            <span class="pre__label">{{ item.label }}</span>
            <span class="pre__state">{{ item.passed ? '已满足' : '未满足' }}</span>
          </li>
        </ul>
        <p v-if="!allPassed" class="warn">
          存在未满足的前置项，开启按钮已禁用。请先处理未满足项，不要尝试绕过——服务端同样会拒绝。
        </p>
      </section>
    </template>
  </section>
</template>

<style scoped>
.page__header { margin-bottom: 14px; }
.page__title { margin: 0 0 4px; color: var(--ink-1); font-weight: 650; font-size: var(--text-title); }
.page__hint { max-width: 78ch; margin: 0; color: var(--ink-3); font-size: var(--text-body); line-height: 1.7; }
.block { padding: 16px 18px; margin-bottom: 14px; background: var(--bg); border: 1px solid var(--border); border-radius: var(--radius-md); }
.block__title { margin: 0 0 10px; color: var(--ink-1); font-weight: 600; font-size: var(--text-section); }
.switch-row { display: flex; gap: 16px; align-items: center; justify-content: space-between; }
.switch-row__title { display: block; color: var(--ink-1); font-weight: 600; font-size: var(--text-section); }
.switch-row__hint { margin: 4px 0 0; color: var(--ink-3); font-size: var(--text-body); }
.on { color: var(--up); font-weight: 600; }
.off { color: var(--ink-3); }
.primary { height: 34px; padding: 0 18px; color: var(--on-accent); font-family: inherit; font-size: var(--text-body); background: var(--accent); border: 1px solid var(--accent); border-radius: var(--radius-sm); cursor: pointer; }
.primary:disabled { cursor: not-allowed; opacity: 0.55; }
.readonly-hint { color: var(--ink-3); font-size: var(--text-label); }
.pre { display: flex; flex-direction: column; gap: 8px; margin: 0; padding: 0; list-style: none; }
.pre__item { display: grid; grid-template-columns: 20px 1fr 80px; gap: 10px; align-items: center; padding: 8px 10px; font-size: var(--text-body); border-radius: var(--radius-sm); }
.pre__item.is-ok { color: var(--ink-1); background: var(--up-soft); }
.pre__item.is-bad { color: var(--warn); background: var(--warn-soft); }
.pre__mark { font-weight: 700; }
.pre__state { color: var(--ink-3); font-size: var(--text-label); text-align: right; }
.warn { padding: 10px 12px; margin: 12px 0 0; color: var(--warn); font-size: var(--text-label); background: var(--warn-soft); border: 1px solid var(--warn-border); border-radius: var(--radius-sm); }
.success { padding: 10px 12px; margin: 12px 0 0; color: var(--up); font-size: var(--text-body); background: var(--up-soft); border: 1px solid var(--up-border); border-radius: var(--radius-sm); }
.alert { padding: 10px 12px; margin: 12px 0 0; color: var(--down); font-size: var(--text-body); background: var(--down-soft); border: 1px solid var(--down-border); border-radius: var(--radius-sm); }
</style>
