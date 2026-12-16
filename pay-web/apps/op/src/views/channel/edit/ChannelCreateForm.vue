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
    optional: {
      adapterImpl: form.adapter_impl,
      costVersion: form.cost_version,
      settleMode: form.settle_mode
    }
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

/*
 * 暴露给父级（`ChannelListView`）驱动。
 *
 * 为什么不在表单里自建「清空 / 提交」按钮：
 * `FormDrawer` 已经有固定底栏（取消 + 提交），页面再放一组就成了
 * **同一个弹窗两组动作按钮**——全屏后尤其糟：页面的那组浮在表单中部、
 * 离视线中心最远，而真正的底栏在 1000px 之外，用户不知道该点哪个。
 * 让父级用底栏按钮调这里的方法，动作只有一处。
 */
defineExpose({ submit, reset, busy })
</script>

<template>
  <form class="create" @submit.prevent="submit">
    <div v-if="errors.length > 0" class="alert" role="alert">
      <p v-for="msg in errors" :key="msg">{{ msg }}</p>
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

    <!--
      右侧信息栏（只在宽屏出现）：把"不可修改说明"和"审批说明"从顶部搬到这里。
      为什么搬：这两段是**参考信息**，读一遍就够；放在字段上方会占掉首行，
      而全屏后字段只有两行、下方大片空白 —— 信息在左、说明在右，
      宽度被真正用上，视线也不用在"读说明"和"填字段"之间上下跳。
    -->
    <aside class="create__aside">
      <div class="create__note" role="note">
        <h3 class="create__note-title">以下三项创建后不可修改</h3>
        <p class="create__note-body">
          渠道编码、渠道类型、SPI 适配器实现。要更换只能新建渠道再把号源迁移过去——
          渠道编码会写进历史交易、对账文件与审计日志，改了等于让过去两年的账无法解释。
        </p>
      </div>
      <div class="create__note">
        <h3 class="create__note-title">提交后会发生什么</h3>
        <p class="create__note-body">
          新建渠道、改能力矩阵、改接口配置、改默认成本版本都必须走审批；
          提交后状态为「待审批」，审批通过才落库。建档本身不等于能收款，
          还需完成通道商协议、号源、上线四要素与场景回执。
        </p>
      </div>
      <div class="create__note">
        <h3 class="create__note-title">通道商与渠道的区别</h3>
        <p class="create__note-body">
          通道商是签约主体（持合同与结算账户），渠道是支付品牌与接口族。
          同一通道商下可以有多个渠道，成本与结算仍归通道商。
        </p>
      </div>
    </aside>
  </form>
</template>

<style scoped>
/*
 * 表单容器：宽屏时「字段 | 说明」两栏，窄屏退回单栏。
 *
 * 两栏的断点用 1100px 而不是 768px：说明栏要读得下去至少需要 280px，
 * 加上字段区最小 4 列 × 220px ≈ 880px，1100px 以下挤两栏会让字段被压成 2 列。
 * 这样在 1080 标准弹窗里仍是单栏（字段可换行），只有"宽/全屏"才真的两栏。
 */
.create {
  display: grid;
  gap: var(--space-4);
  grid-template-columns: minmax(0, 1fr);
  align-content: start;
  padding: var(--space-4) var(--space-5);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

@media (width >= 1100px) {
  .create {
    /* `align-items: stretch` 让右侧信息栏与左侧字段区等高，
     * 后面的说明卡用 margin-top:auto 自然分布，不把空白全堆在页面底部。 */
    grid-template-columns: minmax(0, 1fr) minmax(260px, 340px);
    align-items: stretch;
  }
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

/* ── 右侧信息栏 ─────────────────────────────────────────────────────
 * 只在宽屏出现（窄屏时它为 display:none，说明信息仍可在表单上方找到
 * —— 但窄屏上空间本身紧张，优先保证字段可填）。 */
.create__aside {
  display: none;
  flex-direction: column;
  gap: var(--space-3);
  /* 信息栏铺满剩余高度：这样"空白"落在栏的留白区而不是页面中央 */
  height: 100%;
}

@media (width >= 1100px) {
  .create__aside {
    display: flex;
  }
}

.create__note {
  padding: var(--space-3) var(--space-4);
  background: var(--surface-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.create__note-title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label);
}

.create__note-body {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.7;
}
