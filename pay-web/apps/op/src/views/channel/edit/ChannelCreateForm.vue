<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import {
  ACCESS_MODE_OPTIONS,
  CHANNEL_TYPE_OPTIONS,
  createChannel,
  validateChannelDraft,
  type ChannelAdminView
} from '@/api/channel-edit'

/**
 * 渠道新建表单（需求 §4.10.1「新建渠道」整行）。
 *
 * 必填九项按需求原文列全，其中三项**创建后不可改**：
 * 渠道编码、渠道类型、SPI 适配器实现。表单上直接带"创建后不可修改"的常驻说明，
 * 而不是提交后才报错——用户需要在下手之前就知道这个决定不可逆。
 */
const props = defineProps<{
  channels: readonly ChannelAdminView[]
  readonly: boolean
}>()

const emit = defineEmits<{ done: [message: string] }>()

const form = reactive({
  channel_code: '',
  channel_name: '',
  channel_type: '',
  access_mode: '',
  merchant_no: '',
  adapter_impl: '',
  cost_version: '',
  maintain_window: '',
  settle_mode: ''
})

const errors = ref<readonly string[]>([])
const busy = ref(false)

const codeDuplicated = computed(() =>
  props.channels.some(
    (row) => row.channel_code.toUpperCase() === form.channel_code.trim().toUpperCase()
  )
)

/** 已存在的编码先在前端提示一次（省一次往返），服务端仍会做最终查重。 */
const duplicateHint = computed(() =>
  codeDuplicated.value
    ? `渠道编码 ${form.channel_code.trim()} 已存在。编码全局唯一且创建后不可修改，请换一个。`
    : ''
)

function reset(): void {
  form.channel_code = ''
  form.channel_name = ''
  form.channel_type = ''
  form.access_mode = ''
  form.merchant_no = ''
  form.adapter_impl = ''
  form.cost_version = ''
  form.maintain_window = ''
  form.settle_mode = ''
  errors.value = []
}

async function submit(): Promise<void> {
  errors.value = []
  const found = validateChannelDraft({
    channel_code: form.channel_code,
    channel_name: form.channel_name,
    channel_type: form.channel_type,
    access_mode: form.access_mode,
    merchant_no: form.merchant_no,
    remainOnlyFields: [form.adapter_impl, form.cost_version, form.settle_mode]
  })
  if (found.length > 0) {
    errors.value = found
    return
  }
  if (codeDuplicated.value) {
    errors.value = [duplicateHint.value]
    return
  }
  busy.value = true
  try {
    const created = await createChannel(
      {
        channel_code: form.channel_code.trim().toUpperCase(),
        channel_name: form.channel_name.trim(),
        channel_type: form.channel_type,
        access_mode: form.access_mode,
        merchant_no: form.merchant_no.trim(),
        adapter_impl: form.adapter_impl.trim(),
        cost_version: form.cost_version.trim(),
        maintain_window: form.maintain_window.trim(),
        settle_mode: form.settle_mode.trim()
      },
      createIdempotencyKey()
    )
    emit(
      'done',
      `渠道 ${created.channel_code} 已建档，当前状态「已下线」，未进入路由候选集。` +
        '下一步：登记通道商协议 → 新建号源 → 通过上线四要素 → 取得场景回执后才会进入路由。'
    )
    reset()
  } catch (caught) {
    errors.value = [describeError(caught)]
  } finally {
    busy.value = false
  }
}

/** 错误文案统一走 shared，避免与其它页面口径不一致。 */
const describeError = describeRequestError
</script>

<template>
  <form class="create" @submit.prevent="submit">
    <div class="locked-note" role="note">
      <strong>以下三项创建后不可修改</strong>
      ：渠道编码、渠道类型、SPI 适配器实现。要更换只能新建渠道再把号源迁移过去——
      渠道编码会写进历史交易、对账文件与审计日志，改了等于让过去两年的账无法解释。
    </div>

    <div v-if="errors.length > 0" class="alert" role="alert">
      <p v-for="item in errors" :key="item">{{ item }}</p>
    </div>

    <div class="grid">
      <label class="field">
        <span>渠道编码（全局唯一，创建后不可改）</span>
        <input
          v-model="form.channel_code"
          placeholder="如 WXPAY"
          :disabled="readonly"
          autocomplete="off"
        />
        <small v-if="duplicateHint" class="field__error">{{ duplicateHint }}</small>
      </label>

      <label class="field">
        <span>渠道名称</span>
        <input v-model="form.channel_name" placeholder="如 微信支付" :disabled="readonly" />
      </label>

      <label class="field">
        <span>渠道类型（创建后不可改）</span>
        <select v-model="form.channel_type" :disabled="readonly">
          <option value="">请选择</option>
          <option v-for="item in CHANNEL_TYPE_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>

      <label class="field">
        <span>接入模式</span>
        <select v-model="form.access_mode" :disabled="readonly">
          <option value="">请选择</option>
          <option v-for="item in ACCESS_MODE_OPTIONS" :key="item.value" :value="item.value">
            {{ item.label }}
          </option>
        </select>
      </label>

      <label class="field">
        <span>归属通道商（签约主体）</span>
        <input v-model="form.merchant_no" placeholder="通道商商户号" :disabled="readonly" />
      </label>

      <label class="field">
        <span>SPI 适配器实现（创建后不可改）</span>
        <input
          v-model="form.adapter_impl"
          placeholder="如 wxpay-v3；留空即标「未实现」"
          :disabled="readonly"
        />
        <small class="field__hint">
          留空或填未落地的实现标识时，该渠道会被标为「适配器未实现」并禁止新建号源。
        </small>
      </label>

      <label class="field">
        <span>默认成本版本</span>
        <input v-model="form.cost_version" placeholder="如 v2026.10" :disabled="readonly" />
      </label>

      <label class="field">
        <span>默认维护窗口</span>
        <input v-model="form.maintain_window" placeholder="如 每日 03:00–04:00" :disabled="readonly" />
      </label>

      <label class="field">
        <span>结算方式</span>
        <input v-model="form.settle_mode" placeholder="如 T+1 / D+0" :disabled="readonly" />
      </label>
    </div>

    <footer class="actions">
      <button type="button" class="button is-ghost" :disabled="busy" @click="reset">
        清空
      </button>
      <button type="submit" class="button" :disabled="readonly || busy">
        {{ busy ? '提交中…' : '提交建档（走审批）' }}
      </button>
    </footer>

    <p class="foot-note">
      新建渠道、改能力矩阵、改接口配置、改默认成本版本都必须走审批；提交后状态为「待审批」，
      审批通过才落库。
    </p>
  </form>
</template>

<style scoped>
.create {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.locked-note {
  padding: var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--info-soft);
  border: 1px solid var(--info-border);
  border-radius: var(--radius-sm);
}

.locked-note strong {
  color: var(--info);
  font-weight: 600;
}

.alert {
  padding: var(--space-3);
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.alert p {
  margin: 0;
}

.alert p + p {
  margin-top: var(--space-1);
}

.grid {
  display: grid;
  gap: var(--space-3) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
}

.field__hint {
  color: var(--ink-4);
  font-size: var(--text-label-sm);
  line-height: 1.5;
}

.field__error {
  color: var(--down);
  font-size: var(--text-label-sm);
  line-height: 1.5;
}

.actions {
  display: flex;
  gap: var(--space-2);
  justify-content: flex-end;
}

.foot-note {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}
</style>
