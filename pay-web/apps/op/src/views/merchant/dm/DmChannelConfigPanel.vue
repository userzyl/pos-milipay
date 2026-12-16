<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayModal } from '@pos-web/ui'
import {
  deleteDmChannelConfig,
  fetchDmChannelConfig,
  saveDmChannelConfig,
  type DmChannelConfigItem,
  type DmChannelConfigView
} from '@/api/merchant'
import {
  DM_CHANNEL_SPECS,
  channelSpecOf,
  defaultVersionOf,
  versionSpecOf,
  type ConfigFieldSpec
} from './channel-config-schema'

/**
 * 直连商户 · 渠道接入配置（一商户 × 多渠道 × 版本化字段）。
 *
 * ## 为什么按渠道动态出字段
 *
 * 微信 V3（商户号 / AppID / APIv3 密钥 / 证书序列号 / 私钥）、微信 V2（APIv2 密钥 / p12 证书）、
 * 支付宝公钥模式（应用私钥 + 支付宝公钥）、支付宝证书模式（三张证书）、银联（签名/加密证书）、
 * 数币（运营机构 + 接口密钥）字段完全不同。模板定义在 `channel-config-schema.ts`，
 * 本组件只按「渠道 → 版本 → 字段」渲染，不把任何渠道字段写死在模板里。
 *
 * ## 三条安全约定
 *
 * 1. **密钥只写不读**：后端只回掩码（`sk_****3f2a`），页面展示掩码；密钥框永远回显为空，
 *    留空 = 不修改，填写 = 覆盖。
 * 2. **读写权限分离**：读要 `channel.secret.read`，写要 `channel.secret.write`。
 * 3. **回调必须 HTTPS**：渠道会拒收 HTTP 回调，前端先拦一道。
 */
const props = defineProps<{
  open: boolean
  mchNo: string
  mchName: string
  /** 商户的签约渠道，用作弹窗打开时的默认渠道。 */
  channelCode: string
  canReadSecret: boolean
  canWrite: boolean
}>()

const emit = defineEmits<{ close: []; saved: [message: string] }>()

const loading = ref(false)
const saving = ref(false)
const deleting = ref(false)
const loadError = ref('')
const formError = ref('')

const bundle = ref<DmChannelConfigView | null>(null)
const selectedChannel = ref('')
const selectedVersion = ref('')
/** 当前渠道的表单值：key = 字段名；密钥字段初始为空串（留空不修改）。 */
const config = reactive<Record<string, string>>({})

const channelSpec = computed(() => channelSpecOf(selectedChannel.value))
const versionOptions = computed(() => channelSpec.value?.versions ?? [])
const currentVersionSpec = computed(() =>
  versionSpecOf(selectedChannel.value, selectedVersion.value)
)
const fields = computed<readonly ConfigFieldSpec[]>(() => currentVersionSpec.value?.fields ?? [])

const existing = computed<DmChannelConfigItem | null>(
  () => bundle.value?.configs.find((item) => item.channel_code === selectedChannel.value) ?? null
)

const configuredChannels = computed(() =>
  (bundle.value?.configs ?? []).map((item) => ({
    ...item,
    label: channelSpecOf(item.channel_code)?.label ?? item.channel_code
  }))
)

const ready = computed(() => existing.value?.ready === true)

const certExpired = computed(() => {
  const raw = config['cert_expire_at']
  if (!raw) return false
  const t = Date.parse(raw)
  return Number.isFinite(t) && t < Date.now()
})

/** 按模板重置表单：明文回填已有值或默认值，密钥字段一律留空。 */
function resetForm(): void {
  for (const key of Object.keys(config)) delete config[key]
  const version = versionSpecOf(selectedChannel.value, selectedVersion.value)
  const saved = existing.value?.config ?? {}
  for (const field of version?.fields ?? []) {
    if (field.secret || field.kind === 'password') {
      config[field.key] = ''
    } else {
      config[field.key] = saved[field.key] ?? field.defaultValue ?? ''
    }
  }
}

function applyChannel(channelCode: string, preferredVersion?: string): void {
  const known = channelSpecOf(channelCode)
  selectedChannel.value = known ? channelCode : DM_CHANNEL_SPECS[0]?.code ?? 'WXPAY'
  const saved = bundle.value?.configs.find((item) => item.channel_code === selectedChannel.value)
  const version =
    preferredVersion && known?.versions.some((item) => item.value === preferredVersion)
      ? preferredVersion
      : saved?.config_version || defaultVersionOf(selectedChannel.value)
  selectedVersion.value = version
  formError.value = ''
  resetForm()
}

function switchChannel(code: string): void {
  if (saving.value || deleting.value) return
  applyChannel(code)
}

function switchVersion(version: string): void {
  if (saving.value || deleting.value) return
  selectedVersion.value = version
  formError.value = ''
  resetForm()
}

async function load(): Promise<void> {
  if (!props.canReadSecret) return
  loading.value = true
  loadError.value = ''
  try {
    const data = await fetchDmChannelConfig(props.mchNo)
    bundle.value = data
    applyChannel(props.channelCode || selectedChannel.value || 'WXPAY')
  } catch (caught) {
    loadError.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

watch(
  () => [props.open, props.mchNo],
  ([open]) => {
    if (open) {
      bundle.value = null
      selectedChannel.value = ''
      void load()
    }
  },
  { immediate: true }
)

function validate(): string {
  for (const field of fields.value) {
    const raw = (config[field.key] ?? '').trim()
    const savedMask = existing.value?.config[field.key] ?? ''
    const isSecretInput = field.secret === true || field.kind === 'password'
    if (field.required) {
      // 已保存过密钥的字段允许留空（表示不修改）；首次配置必须填。
      const canKeepExisting = isSecretInput && Boolean(savedMask)
      if (!raw && !canKeepExisting) {
        return `请填写「${field.label}」。`
      }
    }
    if (raw && field.minLength && raw.length < field.minLength) {
      return `「${field.label}」长度不足 ${field.minLength} 位。`
    }
    if (raw && field.maxLength && raw.length > field.maxLength) {
      return `「${field.label}」长度不能超过 ${field.maxLength} 位。`
    }
    if (field.key.includes('notify') && raw && !raw.startsWith('https://')) {
      return `「${field.label}」必须以 https:// 开头：渠道会拒收 HTTP 回调。`
    }
  }
  return ''
}

async function submit(): Promise<void> {
  formError.value = ''
  if (!selectedChannel.value || !selectedVersion.value) {
    formError.value = '请选择渠道与接入版本。'
    return
  }
  const invalid = validate()
  if (invalid) {
    formError.value = invalid
    return
  }
  const payloadConfig: Record<string, string> = {}
  for (const field of fields.value) {
    const value = (config[field.key] ?? '').trim()
    // 密钥字段留空传空串：后端按「保持原值」处理
    payloadConfig[field.key] = value
  }

  saving.value = true
  try {
    const saved = await saveDmChannelConfig(
      {
        mch_no: props.mchNo,
        channel_code: selectedChannel.value,
        config_version: selectedVersion.value,
        config: payloadConfig
      },
      createIdempotencyKey()
    )
    bundle.value = saved
    const item = saved.configs.find((cfg) => cfg.channel_code === selectedChannel.value)
    const label = channelSpec.value?.label ?? selectedChannel.value
    emit(
      'saved',
      item?.ready
        ? `「${props.mchName}」${label}配置已生效。`
        : `「${props.mchName}」${label}配置已保存，但还缺少密钥，商户仍不能发起支付。`
    )
    emit('close')
  } catch (caught) {
    formError.value = describeRequestError(caught)
  } finally {
    saving.value = false
  }
}

/** 删除当前渠道配置（CRUD 的 D）：必须二次确认。 */
async function remove(): Promise<void> {
  if (!existing.value || deleting.value) return
  const label = channelSpec.value?.label ?? selectedChannel.value
  const confirmed =
    typeof window !== 'undefined' && typeof window.confirm === 'function'
      ? window.confirm(
          `确定删除「${props.mchName}」的${label}配置吗？该渠道的密钥与证书将一并删除且不可恢复。`
        )
      : true
  if (!confirmed) return
  deleting.value = true
  formError.value = ''
  try {
    await deleteDmChannelConfig(props.mchNo, selectedChannel.value)
    bundle.value = {
      mch_no: props.mchNo,
      configs: (bundle.value?.configs ?? []).filter(
        (item) => item.channel_code !== selectedChannel.value
      )
    }
    resetForm()
    emit('saved', `已删除「${props.mchName}」的${label}配置。`)
    emit('close')
  } catch (caught) {
    formError.value = describeRequestError(caught)
  } finally {
    deleting.value = false
  }
}
</script>

<template>
  <PayModal
    :open="open"
    :title="`渠道配置 · ${mchName}`"
    subtitle="直连商户用自己的商户号与凭据直连渠道。不同渠道需要填写的字段不同；密钥只显示掩码，留空表示不修改。"
    width="lg"
    @close="emit('close')"
  >
    <p v-if="!canReadSecret" class="dmcfg__forbid">
      当前账号没有渠道凭据的读取权限（<code>channel.secret.read</code>），无法查看渠道配置。
      请向管理员单独申请。
    </p>

    <template v-else>
      <p v-if="loading" class="dmcfg__state">加载中…</p>
      <p v-else-if="loadError" class="dmcfg__error" role="alert">{{ loadError }}</p>

      <form v-else class="dmcfg" @submit.prevent="submit">
        <div class="dmcfg__status">
          <span class="dmcfg__badge" :class="ready ? 'is-on' : 'is-off'">
            {{ ready ? '配置已生效' : existing ? '配置未完成' : '尚未配置' }}
          </span>
          <span class="dmcfg__hint">
            {{
              ready
                ? '商户可以发起该渠道的支付。'
                : '填写必填项并保存后才会生效；密钥字段留空表示沿用已保存的值。'
            }}
          </span>
        </div>

        <div class="dmcfg__grid">
          <label class="dmcfg__field">
            <span>接入渠道</span>
            <select
              :value="selectedChannel"
              :disabled="!canWrite || saving || deleting"
              @change="switchChannel(($event.target as HTMLSelectElement).value)"
            >
              <option v-for="item in DM_CHANNEL_SPECS" :key="item.code" :value="item.code">
                {{ item.label }}
              </option>
            </select>
            <small>{{ channelSpec?.description }}</small>
          </label>

          <div class="dmcfg__field">
            <span>接入版本</span>
            <div v-if="versionOptions.length > 1" class="dmcfg__versions" role="radiogroup" aria-label="接入版本">
              <button
                v-for="item in versionOptions"
                :key="item.value"
                type="button"
                role="radio"
                class="dmcfg__version"
                :class="{ 'is-active': item.value === selectedVersion }"
                :aria-checked="item.value === selectedVersion"
                :disabled="!canWrite || saving || deleting"
                @click="switchVersion(item.value)"
              >
                {{ item.label }}
              </button>
            </div>
            <p v-else class="dmcfg__fixed">{{ versionOptions[0]?.label ?? '—' }}</p>
            <small>不同版本使用不同的凭据与签名方式，请与渠道侧开通的版本保持一致。</small>
          </div>
        </div>

        <div v-if="configuredChannels.length > 0" class="dmcfg__configured">
          <span class="dmcfg__configured-title">该商户已配置渠道：</span>
          <button
            v-for="item in configuredChannels"
            :key="item.channel_code"
            type="button"
            class="dmcfg__chip"
            :class="{ 'is-active': item.channel_code === selectedChannel }"
            @click="switchChannel(item.channel_code)"
          >
            {{ item.label }}
            <em>{{ item.ready ? '已生效' : '未完成' }}</em>
          </button>
        </div>

        <div class="dmcfg__fields">
          <label
            v-for="field in fields"
            :key="field.key"
            class="dmcfg__field"
            :class="{ 'is-wide': field.kind === 'textarea' }"
          >
            <span>
              {{ field.label }}
              <em v-if="field.required" class="dmcfg__required" aria-hidden="true">*</em>
            </span>
            <textarea
              v-if="field.kind === 'textarea'"
              v-model="config[field.key]"
              rows="3"
              :placeholder="
                field.secret && existing?.config[field.key]
                  ? `当前：${existing.config[field.key]}（留空不修改）`
                  : field.placeholder
              "
              :disabled="!canWrite || saving || deleting"
              autocomplete="off"
            />
            <input
              v-else-if="field.kind === 'password' || field.secret"
              v-model="config[field.key]"
              type="password"
              autocomplete="new-password"
              :placeholder="
                existing?.config[field.key]
                  ? `当前：${existing.config[field.key]}（留空不修改）`
                  : field.placeholder || '尚未设置'
              "
              :disabled="!canWrite || saving || deleting"
            />
            <select
              v-else-if="field.options"
              v-model="config[field.key]"
              :disabled="!canWrite || saving || deleting"
            >
              <option value="">请选择</option>
              <option v-for="opt in field.options" :key="opt.value" :value="opt.value">
                {{ opt.label }}
              </option>
            </select>
            <input
              v-else
              v-model="config[field.key]"
              :type="field.kind === 'date' ? 'date' : 'text'"
              :placeholder="field.placeholder"
              :disabled="!canWrite || saving || deleting"
              autocomplete="off"
            />
            <small v-if="field.hint">{{ field.hint }}</small>
            <small v-if="field.key === 'cert_expire_at' && certExpired" class="dmcfg__warn">
              该证书已过期：请先更换证书，否则支付请求会被渠道拒绝。
            </small>
          </label>
        </div>

        <p v-if="formError" class="dmcfg__error" role="alert">{{ formError }}</p>

        <div class="dmcfg__actions">
          <button
            v-if="existing"
            type="button"
            class="btn is-danger"
            :disabled="!canWrite || saving || deleting"
            @click="remove"
          >
            {{ deleting ? '删除中…' : '删除该渠道配置' }}
          </button>
          <button type="button" class="btn" @click="emit('close')">取消</button>
          <button type="submit" class="btn btn--primary" :disabled="!canWrite || saving || deleting">
            {{ saving ? '保存中…' : '保存配置' }}
          </button>
        </div>
        <p v-if="!canWrite" class="dmcfg__readonly">
          当前账号只能查看，不能修改渠道配置（需要 <code>channel.secret.write</code>）。
        </p>
      </form>
    </template>
  </PayModal>
</template>

<style scoped>
.dmcfg {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.dmcfg__status {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 8px 10px;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.dmcfg__badge {
  padding: 2px 8px;
  font-size: 12px;
  border-radius: 10px;
}

.dmcfg__badge.is-on {
  color: var(--up);
  background: var(--up-soft);
}

.dmcfg__badge.is-off {
  color: var(--warn);
  background: var(--warn-soft);
}

.dmcfg__hint {
  color: var(--ink-3);
  font-size: 12px;
}

/* 渠道/版本与凭据字段统一两列等宽：auto-fit 会随字段数改变列数，末行落单时右侧大片留白。 */
.dmcfg__grid,
.dmcfg__fields {
  display: grid;
  gap: 12px 16px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.dmcfg__field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  color: var(--ink-2);
  font-size: 13px;
}

.dmcfg__field.is-wide {
  grid-column: 1 / -1;
}

/* 奇数个字段时让末项横跨两列：既填满容器，也不改变任何字段的语义。 */
.dmcfg__fields > .dmcfg__field:last-child:nth-child(odd):not(.is-wide) {
  grid-column: 1 / -1;
}

.dmcfg__field > span {
  color: var(--ink-2);
  font-weight: 500;
}

.dmcfg__field input,
.dmcfg__field select,
.dmcfg__field textarea {
  width: 100%;
  padding: 0 10px;
  color: var(--ink-1);
  font-family: inherit;
  font-size: 13px;
  background: var(--panel);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.dmcfg__field input,
.dmcfg__field select {
  height: 34px;
}

.dmcfg__field textarea {
  padding: 8px 10px;
  line-height: 1.5;
  resize: vertical;
}

.dmcfg__field input:disabled,
.dmcfg__field select:disabled,
.dmcfg__field textarea:disabled {
  background: var(--panel-2);
  opacity: 0.7;
}

.dmcfg__field small {
  color: var(--ink-4);
  font-size: 12px;
  line-height: 1.5;
}

.dmcfg__required {
  color: var(--down);
  font-style: normal;
}

.dmcfg__versions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.dmcfg__version {
  height: 34px;
  padding: 0 12px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  background: var(--panel);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.dmcfg__version.is-active {
  color: var(--accent);
  font-weight: 600;
  background: var(--accent-soft);
  border-color: var(--accent);
}

.dmcfg__fixed {
  display: flex;
  align-items: center;
  height: 34px;
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
}

.dmcfg__configured {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  font-size: 12px;
}

.dmcfg__configured-title {
  color: var(--ink-3);
}

.dmcfg__chip {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  padding: 3px 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 12px;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-pill);
  cursor: pointer;
}

.dmcfg__chip em {
  color: var(--ink-4);
  font-style: normal;
}

.dmcfg__chip.is-active {
  color: var(--accent);
  background: var(--accent-soft);
  border-color: var(--accent);
}

.dmcfg__error {
  padding: 8px 10px;
  margin: 0;
  color: var(--down);
  font-size: 13px;
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.dmcfg__warn {
  color: var(--warn);
}

.dmcfg__forbid,
.dmcfg__state,
.dmcfg__readonly {
  padding: 10px 12px;
  margin: 0;
  color: var(--ink-2);
  font-size: 13px;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.btn {
  height: 34px;
  padding: 0 var(--space-4);
  color: var(--ink-2);
  font-family: inherit;
  font-weight: 600;
  font-size: var(--text-label);
  background: var(--panel);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.btn:hover:not(:disabled) {
  color: var(--accent);
  border-color: var(--accent);
}

.btn--primary {
  color: var(--on-accent);
  background-color: var(--accent);
  background-image: var(--accent-gradient);
  border-color: transparent;
}

.btn--primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.btn--primary:hover:not(:disabled) {
  color: var(--on-accent);
  filter: brightness(1.06);
}

.btn.is-danger {
  color: var(--down);
  background: var(--down-soft);
  border-color: var(--down-border);
}

.btn.is-danger:hover:not(:disabled) {
  color: var(--down);
  border-color: var(--down);
}

.dmcfg__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  justify-content: flex-end;
}

/* 窄屏单列：凭据字段较长，单列更易读；取消末项跨列避免空列。 */
@media (width < 768px) {
  .dmcfg__grid,
  .dmcfg__fields {
    grid-template-columns: minmax(0, 1fr);
  }

  .dmcfg__fields > .dmcfg__field:last-child:nth-child(odd):not(.is-wide) {
    grid-column: auto;
  }
}
</style>
