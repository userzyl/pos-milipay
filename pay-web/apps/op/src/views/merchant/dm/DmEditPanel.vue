<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError, maskMobile } from '@pos-web/shared'
import { PayDrawer } from '@pos-web/ui'
import { editPolicy, updateDirectCommon, type DmEditableField } from '@/api/dm-admin'

/**
 * 编辑与变更（需求 §7.1.3）。
 *
 * 这一屏的核心不是"表单"，是**五类字段的可改边界**：
 * 哪些直接改、哪些要审批、哪些根本不允许原地改。边界写错比没有编辑功能更危险——
 * 例如允许直连商户自助改主体，等于允许"换主体套用原协议"；
 * 允许原地改渠道商户号，历史交易就再也追不回来了。
 *
 * 因此每类字段的 note 由 `editPolicy()` 统一给出并**原样展示**，
 * 页面不另写一套解释（两套解释必然漂移，最终没人知道哪套是真的）。
 */
const props = defineProps<{
  open: boolean
  mchNo: string
  mchName: string
  /** 通用编辑权限（`dm.mch.update` 的能力体现）。 */
  canUpdate: boolean
}>()
const emit = defineEmits<{ close: []; saved: [notice: string] }>()

const FIELDS: readonly { key: DmEditableField; label: string }[] = [
  { key: 'common', label: '通用字段' },
  { key: 'subject', label: '主体信息' },
  { key: 'settle_account', label: '结算账户' },
  { key: 'channel_sign', label: '渠道签约商户号' },
  { key: 'rate', label: '费率' }
]

const active = ref<DmEditableField>('common')
const common = reactive({ short_name: '', contact_name: '', contact_mobile: '', address: '', remark: '' })
const busy = ref(false)
const actionError = ref('')
const notice = ref('')

const policy = computed(() => editPolicy(active.value))
const commonEditable = computed(() => props.canUpdate && policy.value.directEdit)

function errorOf(caught: unknown): string {
  return describeRequestError(caught)
}

async function saveCommon(): Promise<void> {
  if (!commonEditable.value) return
  busy.value = true
  actionError.value = ''
  notice.value = ''
  try {
    const result = await updateDirectCommon(
      {
        mch_no: props.mchNo,
        short_name: common.short_name.trim() || undefined,
        contact_name: common.contact_name.trim() || undefined,
        contact_mobile: common.contact_mobile.trim() || undefined,
        address: common.address.trim() || undefined,
        remark: common.remark.trim() || undefined
      },
      createIdempotencyKey()
    )
    notice.value = result.note
    emit('saved', result.note)
  } catch (caught) {
    actionError.value = errorOf(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <PayDrawer
    :open="open"
    title="编辑与变更"
    :subtitle="`${mchName} · ${mchNo}：五类字段的可改边界不同，逐类看清再动手`"
    width="lg"
    @close="emit('close')"
  >
    <nav class="field-tabs" aria-label="字段类别">
      <button
        v-for="field in FIELDS"
        :key="field.key"
        type="button"
        class="field-tabs__item"
        :class="{ 'is-active': active === field.key }"
        :aria-current="active === field.key ? 'true' : undefined"
        @click="active = field.key"
      >
        {{ field.label }}
      </button>
    </nav>

    <section class="policy" :data-direct="policy.directEdit">
      <p class="policy__head">
        <strong>{{ policy.directEdit ? '可直接修改' : '需审批，页内不直接改' }}</strong>
        <span v-if="policy.requiresApproval" class="policy__tag">需审批</span>
        <span v-else class="policy__tag is-ok">留痕即生效</span>
      </p>
      <p class="policy__note">{{ policy.note }}</p>
    </section>

    <template v-if="active === 'common'">
      <div v-if="commonEditable" class="form-grid">
        <label class="field">
          <span>商户简称</span>
          <input v-model="common.short_name" />
        </label>
        <label class="field">
          <span>联系人</span>
          <input v-model="common.contact_name" />
        </label>
        <label class="field">
          <span>联系电话</span>
          <input v-model="common.contact_mobile" inputmode="numeric" />
        </label>
        <label class="field">
          <span>地址</span>
          <input v-model="common.address" />
        </label>
        <label class="field">
          <span>备注</span>
          <input v-model="common.remark" />
        </label>
      </div>
      <p v-else class="page__info">
        当前账号无通用编辑权限，可编辑的输入项不出现。按 §7.1.5：平台风控可停用但不能建户；
        平台运营可改通用字段但不能改结算账户。
      </p>
      <p v-if="common.contact_mobile" class="mask-echo">
        掩码回显：{{ maskMobile(common.contact_mobile) }}
      </p>
      <div v-if="commonEditable" class="pane__actions">
        <button type="button" class="button" :disabled="busy" @click="saveCommon">
          {{ busy ? '保存中' : '保存通用字段' }}
        </button>
      </div>
    </template>

    <template v-else>
      <p class="blocked-note">
        本类字段<strong>不能在页内直接改</strong>，原因见上。请按对应流程发起：
      </p>
      <ul class="routes">
        <li v-if="active === 'subject'">
          主体信息变更须由平台审批后修改。<strong>直连商户自助修改主体名称会被拒</strong>，
          提示「请提交变更申请」——这是防换主体套用原协议，不是流程繁琐。
        </li>
        <li v-else-if="active === 'settle_account'">
          结算账户变更须走五项验真，通过后 **T+1 生效**；变更当日已生成的划付仍打旧账户。
          平台运营不能改结算账户，须财务复核。
        </li>
        <li v-else-if="active === 'channel_sign'">
          换商户号 = <strong>重新签约</strong>。不允许原地改，否则历史交易无法按原商户号追溯；
          正确做法是发起重新签约并保留旧协议快照。
        </li>
        <li v-else-if="active === 'rate'">
          费率由平台配置，走 §5.7 调价流程：试算 → 校验 → 审批 → 生效 → 快照。
          审批通过 <strong>不等于</strong> 已生效，还需再执行一次「生效」。
        </li>
      </ul>
    </template>

    <p v-if="actionError" class="page__error" role="alert">{{ actionError }}</p>
    <p v-if="notice" class="page__info" role="status">{{ notice }}</p>

    <template #footer>
      <button type="button" class="button is-ghost" @click="emit('close')">关闭</button>
    </template>
  </PayDrawer>
</template>

<style scoped>
.field-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-1);
  margin-bottom: var(--space-3);
}

.field-tabs__item {
  padding: 4px var(--space-3);
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--panel-2);
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  cursor: pointer;
}

.field-tabs__item.is-active {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

.policy {
  padding: var(--space-3);
  margin-bottom: var(--space-3);
  background: var(--panel-2);
  border-left: 3px solid var(--warn);
  border-radius: var(--radius-sm);
}

.policy[data-direct='true'] {
  border-left-color: var(--up);
}

.policy__head {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  margin: 0 0 4px;
  color: var(--ink-1);
  font-size: var(--text-body);
}

.policy__tag {
  padding: 0 var(--space-2);
  color: var(--warn);
  font-size: var(--text-label);
  line-height: 20px;
  background: var(--warn-soft);
  border-radius: var(--radius-pill);
}

.policy__tag.is-ok {
  color: var(--up);
  background: var(--up-soft);
}

.policy__note {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}

.mask-echo {
  margin: var(--space-2) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.blocked-note {
  margin: var(--space-2) 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
}

.routes {
  margin: 0;
  padding-left: var(--space-4);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.8;
}

.routes strong {
  color: var(--ink-2);
}
</style>
