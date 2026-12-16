<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { createIdempotencyKey, describeRequestError, statusLabel } from '@pos-web/shared'
import { createSource, SOURCE_STATUS_FLOW } from '@/api/source-edit'
import type { ChannelAdminView } from '@/api/channel-edit'
import type { SpView } from '@/api/sp'

/**
 * 号源新建表单（需求 §4.10.2「新建」行）。
 *
 * 必填七项：归属服务商、渠道、区域标签、通道商模式、号源名称、成本版本、凭证引用。
 *
 * 「适配器未实现的渠道禁止新建号源」放在选择器层面处理：
 * 这些渠道在下拉里**标注"未实现"但仍可选**——完全移除会让运营以为渠道不存在；
 * 选中后立即给禁用原因并锁住提交按钮，比提交后才报错清楚得多。
 */
const props = defineProps<{
  channels: readonly ChannelAdminView[]
  providers: readonly SpView[]
  blockedChannels: readonly string[]
  readonly: boolean
}>()

const emit = defineEmits<{ done: [message: string] }>()

const form = reactive({
  sp_no: '',
  channel_code: '',
  region_tag: '',
  access_mode: '',
  source_name: '',
  cost_version: '',
  credential_ref: ''
})
const errors = ref<readonly string[]>([])
const busy = ref(false)

const pickedChannel = computed(
  () => props.channels.find((row) => row.channel_code === form.channel_code) ?? null
)
const adapterBlocked = computed(() => pickedChannel.value?.adapter_ready === false)

/** 接入模式从渠道继承（号源的通道商模式必须与渠道一致，不一致不允许建档）。 */
watch(pickedChannel, (value) => {
  form.access_mode = value?.access_mode ?? ''
})

function submit(): void {
  errors.value = []
  const found: string[] = []
  if (!form.sp_no) found.push('归属服务商必填：一号源只归一个服务商，变更归属只能走迁移换绑')
  if (!form.channel_code) found.push('渠道必填')
  if (!form.region_tag.trim()) {
    found.push(
      '区域标签必填：号源唯一性按「服务商 + 渠道 + 区域标签」判定（§3.7 ②）。不同区域的收单主体与税务归属可能不同，必须分开建号源'
    )
  }
  if (!form.source_name.trim()) found.push('号源名称必填')
  if (!form.cost_version.trim()) found.push('成本版本必填')
  if (!form.credential_ref.trim()) found.push('凭证引用必填：凭证作用域是号源，不是渠道或租户')
  if (adapterBlocked.value) {
    found.push(
      `渠道「${pickedChannel.value?.channel_name}」的适配器未实现，禁止新建号源。请先完成适配器实现并过联调清单。`
    )
  }
  if (found.length > 0) {
    errors.value = found
    return
  }
  void run()
}

async function run(): Promise<void> {
  busy.value = true
  try {
    const created = await createSource(
      {
        sp_no: form.sp_no,
        channel_code: form.channel_code,
        region_tag: form.region_tag.trim(),
        access_mode: form.access_mode,
        source_name: form.source_name.trim(),
        cost_version: form.cost_version.trim(),
        credential_ref: form.credential_ref.trim()
      },
      createIdempotencyKey()
    )
    emit(
      'done',
      `号源 ${created.source_no} 已建档，当前状态「未生效」。` +
        'EFFECTIVE 之前必须过上线四要素（渠道建档 / 协议登记 / 凭证装配 / 场景回执），否则不进路由候选集。'
    )
    form.source_name = ''
    form.cost_version = ''
    form.credential_ref = ''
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
  <form class="form" @submit.prevent="submit">
    <div class="state-note" role="note">
      <strong>状态机是单向的</strong>
      ：{{ SOURCE_STATUS_FLOW.map((code) => statusLabel('sourceStatus', code)).join(' → ') }}。到达「已下线」之后
      <strong>不可再启用</strong>，只能新建号源；历史交易仍按原号源统计。
    </div>

    <div v-if="errors.length > 0" class="alert" role="alert">
      <p v-for="item in errors" :key="item">{{ item }}</p>
    </div>

    <div class="grid">
      <label class="field">
        <span>归属服务商（创建后不可改）</span>
        <select v-model="form.sp_no" :disabled="props.readonly">
          <option value="">请选择服务商</option>
          <option v-for="row in props.providers" :key="row.sp_no" :value="row.sp_no">
            {{ row.sp_no }} · {{ row.sp_name }}
          </option>
        </select>
      </label>

      <label class="field">
        <span>渠道（创建后不可改）</span>
        <select v-model="form.channel_code" :disabled="props.readonly">
          <option value="">请选择渠道</option>
          <option v-for="row in props.channels" :key="row.channel_code" :value="row.channel_code">
            {{ row.channel_code }} · {{ row.channel_name
            }}{{ row.adapter_ready ? '' : '（未实现）' }}
          </option>
        </select>
      </label>

      <label class="field">
        <span>区域标签（服务商 + 渠道 + 区域 唯一）</span>
        <input
          v-model="form.region_tag"
          placeholder="如 华东 / 华南 / 西北"
          :disabled="props.readonly"
        />
        <small>不同区域的收单主体与税务归属可能不同，必须分开建号源，不能共用</small>
      </label>

      <label class="field">
        <span>通道商模式（随渠道继承，不可改）</span>
        <input :value="form.access_mode" readonly placeholder="选择渠道后自动填充" />
      </label>

      <label class="field">
        <span>号源名称</span>
        <input v-model="form.source_name" placeholder="如 A 公司餐饮主号源" :disabled="props.readonly" />
      </label>

      <label class="field">
        <span>成本版本</span>
        <input v-model="form.cost_version" placeholder="如 v2026.10" :disabled="props.readonly" />
      </label>

      <label class="field">
        <span>凭证引用</span>
        <input
          v-model="form.credential_ref"
          placeholder="凭证编号（凭证作用域是号源）"
          :disabled="props.readonly"
        />
      </label>
    </div>

    <p v-if="adapterBlocked" class="warn" role="alert">
      渠道「{{ pickedChannel?.channel_name }}」的适配器未实现，禁止新建号源。
      {{ props.blockedChannels.length }} 个渠道当前处于未实现状态：{{ props.blockedChannels.join('、') }}。
      已有号源只允许停用。
    </p>

    <footer class="actions">
      <button type="submit" class="button" :disabled="props.readonly || busy || adapterBlocked">
        {{ busy ? '提交中…' : '提交建档' }}
      </button>
    </footer>
  </form>
</template>

<style scoped>
.form {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.state-note {
  padding: var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--panel-2);
  border-left: 3px solid var(--accent);
  border-radius: var(--radius-sm);
}

.state-note strong {
  font-weight: 600;
}

.state-note code {
  padding: 1px 5px;
  color: var(--ink-1);
  font-family: var(--font-mono);
  font-size: var(--text-label-sm);
  background: var(--panel-3);
  border-radius: var(--radius-xs);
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

.warn {
  padding: var(--space-3);
  margin: 0;
  color: var(--warn);
  font-size: var(--text-label);
  line-height: 1.7;
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.grid {
  display: grid;
  gap: var(--space-3) var(--space-4);
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
}

.actions {
  display: flex;
  justify-content: flex-end;
}
</style>
