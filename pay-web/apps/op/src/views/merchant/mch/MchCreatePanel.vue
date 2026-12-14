<script setup lang="ts">
import { reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayDrawer } from '@pos-web/ui'
import { createMchDraft, type MchCreateResult } from '@/api/mch-create'
import MchCreateForm from './MchCreateForm.vue'

/**
 * 间连商户建档（§6.3 第 ① 步「资料校验」）。
 *
 * ══════════════════════════════════════════════════════════════════════
 * 只做第 ① 步，理由写在 `api/mch-create.ts` 顶部，此处只重申结论：
 * ②–⑦ 全部依赖真实渠道对接（提交、二维码、扫码签约、轮询、下发子商户号、绑应用），
 * 没有对接就做出来的是"看起来能走完、实际什么都没发生"的假实现——
 * 运营会以为商户已进件成功，真去收款时才发现渠道侧没有这条记录。
 * 所以建档产出的是**草稿**，并明确指向「服务商管理 → 代客进件」继续。
 * ══════════════════════════════════════════════════════════════════════
 */
const props = defineProps<{
  open: boolean
  spOptions: readonly { readonly sp_no: string; readonly sp_name: string }[]
  canCreate: boolean
}>()

const emit = defineEmits<{ close: []; created: [mchNo: string, notice: string] }>()

const form = reactive({
  sp_no: '',
  mch_name: '',
  license_no: '',
  legal_name: '',
  contact_name: '',
  contact_mobile: '',
  category_code: ''
})

const busy = ref(false)
const actionError = ref('')
const result = ref<MchCreateResult | null>(null)

const missing = (): string[] => {
  const gaps: string[] = []
  if (!form.sp_no) gaps.push('归属服务商')
  if (!form.mch_name.trim()) gaps.push('商户名称')
  if (!form.license_no.trim()) gaps.push('统一社会信用代码')
  if (!form.legal_name.trim()) gaps.push('法人姓名')
  if (!form.contact_name.trim()) gaps.push('联系人')
  if (!form.contact_mobile.trim()) gaps.push('联系人手机号')
  if (!form.category_code) gaps.push('经营类目')
  return gaps
}

function reset(): void {
  form.sp_no = ''
  form.mch_name = ''
  form.license_no = ''
  form.legal_name = ''
  form.contact_name = ''
  form.contact_mobile = ''
  form.category_code = ''
  actionError.value = ''
  result.value = null
}

async function submit(): Promise<void> {
  if (!props.canCreate) return
  const gaps = missing()
  if (gaps.length > 0) {
    actionError.value = `还缺：${gaps.join('、')}。第 ① 步资料校验不通过。`
    return
  }
  busy.value = true
  actionError.value = ''
  result.value = null
  try {
    const created = await createMchDraft(
      {
        sp_no: form.sp_no,
        mch_name: form.mch_name.trim(),
        license_no: form.license_no.trim().toUpperCase(),
        legal_name: form.legal_name.trim(),
        contact_name: form.contact_name.trim(),
        contact_mobile: form.contact_mobile.trim(),
        category_code: form.category_code
      },
      createIdempotencyKey()
    )
    result.value = created
    emit('created', created.mch_no, created.next_step)
  } catch (caught) {
    // 唯一性与禁入类目的拒绝原因必须原样给出：运营需要知道是"重复执照"还是"类目禁入"。
    actionError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

function close(): void {
  reset()
  emit('close')
}
</script>

<template>
  <PayDrawer
    :open="open"
    title="新建间连商户"
    subtitle="第 ① 步 · 资料校验：只建草稿，后续七步在「代客进件」继续"
    width="lg"
    @close="close"
  >
    <p class="intro">
      建档只完成<strong>第 ① 步资料校验</strong>（同服务商下执照唯一 + 类目非禁入），
      产出<strong>草稿</strong>，不等于已开通。第 ②–⑦ 步依赖渠道接口、超管扫码与审核轮询，
      请到「服务商与商户 → 服务商管理 → 代客进件」按七步流程继续。
    </p>

    <MchCreateForm v-model="form" :sp-options="spOptions" />

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>

    <section v-if="result" class="result">
      <h3 class="result__title">第 ① 步通过，已建草稿</h3>
      <dl class="result__grid">
        <div>
          <dt>商户号</dt>
          <dd>{{ result.mch_no }}</dd>
        </div>
        <div>
          <dt>申请单号</dt>
          <dd>{{ result.apply_no }}</dd>
        </div>
        <div>
          <dt>当前状态</dt>
          <dd>{{ result.status === 'DRAFT' ? '草稿（DRAFT）' : result.status }}</dd>
        </div>
      </dl>
      <ul class="checks">
        <li v-for="check in result.checks" :key="check.item">
          <span class="checks__mark" aria-hidden="true">{{ check.passed ? '✓' : '○' }}</span>
          <strong>{{ check.item }}</strong>：{{ check.note }}
        </li>
      </ul>
      <p class="result__next">{{ result.next_step }}</p>
    </section>

    <template #footer>
      <button type="button" class="button is-ghost" @click="close">关闭</button>
      <button
        v-if="canCreate && !result"
        type="button"
        class="button"
        :disabled="busy"
        @click="submit"
      >
        {{ busy ? '建档中' : '建立草稿' }}
      </button>
    </template>
  </PayDrawer>
</template>

<style scoped>
.intro {
  margin: 0 0 var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}

.intro strong {
  color: var(--ink-1);
}

.result {
  padding: var(--space-3);
  margin-top: var(--space-3);
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-md);
}

.result__title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label-sm);
  letter-spacing: 0.06em;
}

.result__grid {
  display: grid;
  gap: var(--space-2) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  margin: 0 0 var(--space-2);
}

.result__grid dt {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.result__grid dd {
  margin: 2px 0 0;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.checks {
  margin: 0;
  padding-left: var(--space-4);
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.8;
}

.checks__mark {
  margin-right: var(--space-1);
  color: var(--up);
  font-weight: 600;
}

.result__next {
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.75;
}
</style>
