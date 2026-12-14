<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayPageState } from '@pos-web/ui'
import { fetchChannels, type ChannelView } from '@/api/channel'
import { fetchAdminSources, type SourceView } from '@/api/source'
import { assignSpChannels } from '@/api/sp-onboard'

/**
 * ④ 分配可用渠道与号源（需求 §5.1 A 路径第四步）。
 *
 * **至少一个渠道**是硬门（fixtures 会拒）：建了号但不给渠道，服务商登录后
 * 什么也干不了，却会以为"平台已经开通了"。与其让它自己发现空转，
 * 不如在分配这一步就拦住并说清原因。
 *
 * 号源可先不选（后续再分配），但界面上明说"不选就等于现在还不能代客进件"。
 */
const props = defineProps<{
  spNo: string
  /** 已分配过渠道时只展示结论。 */
  assigned: boolean
  channelCount: number
  sourceCount: number
  readonly: boolean
}>()

const emit = defineEmits<{ done: [channelCount: number, sourceCount: number] }>()

const channels = ref<readonly ChannelView[]>([])
const sources = ref<readonly SourceView[]>([])
const pickedChannels = ref<readonly string[]>([])
const pickedSources = ref<readonly string[]>([])

const loading = ref(true)
const loadError = ref('')
const submitError = ref('')
const busy = ref(false)

/** 只有启用中的渠道可选：下线渠道分配过去等于给了个死通道。 */
const enabledChannels = computed(() => channels.value.filter((row) => row.status === 'ENABLED'))

/** 号源按已选渠道过滤：不能给一个还没分配的渠道配号源。 */
const candidateSources = computed(() =>
  pickedChannels.value.length === 0
    ? []
    : sources.value.filter((row) => pickedChannels.value.includes(row.channel_code))
)

const canSubmit = computed(() => pickedChannels.value.length > 0 && !props.readonly)

function toggle(list: readonly string[], code: string): readonly string[] {
  return list.includes(code) ? list.filter((item) => item !== code) : [...list, code]
}

function onToggleChannel(code: string): void {
  pickedChannels.value = toggle(pickedChannels.value, code)
  // 取消渠道时同步移除它名下的号源，避免提交出"号源属于未分配渠道"的矛盾组合。
  pickedSources.value = pickedSources.value.filter((no) =>
    candidateSources.value.some((row) => row.source_no === no)
  )
}

function onToggleSource(no: string): void {
  pickedSources.value = toggle(pickedSources.value, no)
}

async function load(): Promise<void> {
  loading.value = true
  loadError.value = ''
  try {
    const [channelRows, sourceRows] = await Promise.all([fetchChannels(), fetchAdminSources({})])
    channels.value = channelRows
    sources.value = sourceRows
  } catch (caught) {
    loadError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

async function submit(): Promise<void> {
  submitError.value = ''
  if (pickedChannels.value.length === 0) {
    submitError.value = '至少选择一个渠道，否则服务商登录后无事可做。'
    return
  }
  busy.value = true
  try {
    const result = await assignSpChannels(
      {
        sp_no: props.spNo,
        channel_codes: pickedChannels.value,
        source_nos: pickedSources.value
      },
      createIdempotencyKey()
    )
    emit('done', result.channel_count, result.source_count)
  } catch (caught) {
    submitError.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="assign">
    <p v-if="assigned" class="assign__done">
      已分配 {{ channelCount }} 个渠道、{{ sourceCount }} 个号源。
      <strong v-if="sourceCount === 0">号源为 0 时还不能代客进件</strong>，需要补充分配号源。
    </p>

    <template v-else>
      <PayPageState v-if="loading" state="loading" surface="plain" />
      <p v-else-if="loadError" class="assign__error" role="alert">{{ loadError }}</p>

      <template v-else>
        <h3 class="assign__title">可用渠道 <span class="assign__req">至少 1 个</span></h3>
        <p v-if="enabledChannels.length === 0" class="assign__empty">
          平台当前没有「启用」状态的渠道，因此无法分配。请先在「渠道列表」把至少一个渠道置为启用，
          再回到这里分配——这是平台侧配置缺失，不是本页出错。
        </p>
        <div v-else class="assign__choices">
          <label v-for="row in enabledChannels" :key="row.channel_code" class="assign__choice">
            <input
              type="checkbox"
              :checked="pickedChannels.includes(row.channel_code)"
              :disabled="readonly"
              @change="onToggleChannel(row.channel_code)"
            />
            <span class="assign__name">{{ row.channel_name }}</span>
            <span class="assign__code">{{ row.channel_code }}</span>
          </label>
        </div>

        <h3 class="assign__title">可用号源 <span class="assign__opt">可后补</span></h3>
        <p v-if="pickedChannels.length === 0" class="assign__empty">
          先勾选渠道，再选号源——号源必须落在已分配的渠道下，不能跨渠道配。
        </p>
        <p v-else-if="candidateSources.length === 0" class="assign__empty">
          所选渠道下暂无可用号源。可以先完成分配，稍后在「号源分配」页补充；
          但号源为 0 时服务商还不能代客进件。
        </p>
        <div v-else class="assign__choices">
          <label v-for="row in candidateSources" :key="row.source_no" class="assign__choice">
            <input
              type="checkbox"
              :checked="pickedSources.includes(row.source_no)"
              :disabled="readonly"
              @change="onToggleSource(row.source_no)"
            />
            <span class="assign__name">{{ row.source_name }}</span>
            <span class="assign__code">{{ row.source_no }}</span>
          </label>
        </div>

        <p v-if="submitError" class="assign__error" role="alert">{{ submitError }}</p>

        <div class="assign__actions">
          <button
            type="button"
            class="assign__primary"
            :disabled="!canSubmit || busy"
            @click="submit"
          >
            {{ busy ? '提交中' : '确认分配' }}
          </button>
          <span v-if="!canSubmit && !readonly" class="assign__hint">
            未选渠道时按钮不可点：没有任何渠道的服务商登录后无事可做。
          </span>
        </div>
      </template>
    </template>
  </div>
</template>

<style scoped>
.assign__done {
  padding: 10px 12px;
  margin: 0;
  color: var(--up);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-sm);
}

.assign__title {
  margin: var(--space-3) 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-body);
}

.assign__req {
  padding: 1px 6px;
  margin-left: 6px;
  color: var(--warn);
  font-weight: 500;
  font-size: 11px;
  background: var(--warn-soft);
  border-radius: var(--radius-pill);
}

.assign__opt {
  padding: 1px 6px;
  margin-left: 6px;
  color: var(--ink-3);
  font-weight: 500;
  font-size: 11px;
  background: var(--panel-2);
  border-radius: var(--radius-pill);
}

.assign__choices {
  display: grid;
  gap: var(--space-2);
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
}

.assign__choice {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  padding: 8px 10px;
  font-size: var(--text-body);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.assign__name {
  color: var(--ink-1);
}

.assign__code {
  margin-left: auto;
  color: var(--ink-4);
  font-variant-numeric: tabular-nums;
  font-size: 11px;
}

.assign__empty {
  padding: 10px 12px;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.assign__error {
  padding: 10px 12px;
  margin: var(--space-3) 0 0;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.assign__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  margin-top: var(--space-4);
}

.assign__primary {
  height: 34px;
  padding: 0 18px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.assign__primary:disabled {
  background: var(--ink-4);
  cursor: not-allowed;
}

.assign__hint {
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
