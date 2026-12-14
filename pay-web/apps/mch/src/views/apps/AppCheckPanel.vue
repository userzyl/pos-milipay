<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { pingHelper, type MchAppRow } from '@/api/mch'

/**
 * 子页三：接入自检（08 §4.1 表三 + 硬规则 7）。
 *
 * 能真跑的只有免签 GET ping；其余四项都要应用密钥签名，控制台按设计不持有密钥，
 * 因此给出可复制的模板与下一步，不伪造“通过”。
 */
const props = defineProps<{ apps: readonly MchAppRow[] }>()

interface CheckRow {
  readonly key: string
  readonly label: string
  readonly how: string
  readonly runnable: boolean
  readonly next: string
}

const CHECKS: readonly CheckRow[] = [
  {
    key: 'ping-get',
    label: 'GET 探活',
    how: '免签请求 /v1/helper/ping，验证网络与域名解析',
    runnable: true,
    next: '失败先查域名、证书与出口 IP 是否在应用白名单内'
  },
  {
    key: 'ping-post',
    label: 'POST 签名探活',
    how: '带 app_id 与 HMAC_SHA256 签名请求同一路径，回包含 key_id',
    runnable: false,
    next: '在你自己的服务器上用密钥签名后重试；密钥只在生成时出现一次'
  },
  {
    key: 'sign-verify',
    label: '签名自测',
    how: 'POST /v1/helper/sign/verify，平台重算规范化串并比对签名',
    runnable: false,
    next: '沙箱环境才开放；生产返回“不支持”，不要用它判断生产签名对错'
  },
  {
    key: 'callback-test',
    label: '回调测试',
    how: '由平台向你配置的回调地址投递一条测试通知',
    runnable: false,
    next: '平台侧通知投递未开通时明确返回“能力未开通”；先保证回调地址 HTTPS 可公网访问'
  },
  {
    key: 'sandbox-first',
    label: '沙箱首笔',
    how: '在沙箱用最小金额走通下单到回调全链路',
    runnable: false,
    next: '先通过签名自测，再用沙箱应用发起一笔；失败拿 request_id 找平台'
  }
]

interface CheckState {
  status: 'idle' | 'pass' | 'fail' | 'blocked'
  detail: string
  requestId: string
  ms: number | null
}

const appId = ref(props.apps[0]?.appId ?? '')
const states = reactive<Record<string, CheckState>>({})
const running = ref('')

const curlTemplate = computed(
  () => `# 在服务器侧用应用密钥签名（密钥只在创建时显示一次）
curl -sS https://<平台域名>/v1/helper/ping \\
  -H 'X-App-Id: ${appId.value || '<app_id>'}' \\
  -H 'X-Timestamp: <秒级时间戳>' \\
  -H 'X-Nonce: <随机串>' \\
  -H 'X-Signature: <HMAC_SHA256(canonical)>'`
)

function stateOf(key: string): CheckState {
  return states[key] ?? { status: 'idle', detail: '', requestId: '', ms: null }
}

async function run(key: string): Promise<void> {
  const check = CHECKS.find((item) => item.key === key)
  if (!check) return
  if (!check.runnable) {
    states[key] = {
      status: 'blocked',
      detail: check.next,
      requestId: '',
      ms: null
    }
    return
  }
  running.value = key
  const startedAt = performance.now()
  try {
    const data = await pingHelper()
    states[key] = {
      status: data.status === 'pong' ? 'pass' : 'fail',
      detail: data.status === 'pong' ? '回包 pong，网络与域名可达' : `回包异常：${data.status}`,
      requestId: '',
      ms: Math.round(performance.now() - startedAt)
    }
  } catch (caught) {
    const requestId =
      caught instanceof Error && 'requestId' in caught && typeof caught.requestId === 'string'
        ? caught.requestId
        : ''
    states[key] = {
      status: 'fail',
      detail: caught instanceof Error ? `${caught.message}。下一步：${check.next}` : check.next,
      requestId,
      ms: Math.round(performance.now() - startedAt)
    }
  } finally {
    running.value = ''
  }
}

function label(status: CheckState['status']): string {
  if (status === 'pass') return '通过'
  if (status === 'fail') return '未通过'
  if (status === 'blocked') return '需服务端密钥'
  return '未运行'
}

async function copyTemplate(): Promise<void> {
  try {
    await navigator.clipboard.writeText(curlTemplate.value)
  } catch {
    /* 剪贴板不可用时保持文本可选，不做提示 */
  }
}
</script>

<template>
  <div>
    <p class="pane__title">接入自检</p>
    <p class="hint">
      只跑真实请求：通过显示耗时，失败带 request_id 与下一步。控制台按设计不持有应用密钥，
      签名类检查给出服务器侧模板。
    </p>

    <label class="field inline">
      <span>应用</span>
      <select v-model="appId">
        <option value="">未选择</option>
        <option v-for="app in apps" :key="app.appId" :value="app.appId">
          {{ app.appName }}（{{ app.appId }}）
        </option>
      </select>
    </label>

    <ul class="checks">
      <li
        v-for="check in CHECKS"
        :key="check.key"
        class="check"
        :class="`is-${stateOf(check.key).status}`"
      >
        <div class="check__main">
          <strong>{{ check.label }}</strong>
          <span class="check__how">{{ check.how }}</span>
        </div>
        <div class="check__meta">
          <span class="check__status">{{ label(stateOf(check.key).status) }}</span>
          <span v-if="stateOf(check.key).ms !== null" class="tabular">
            {{ stateOf(check.key).ms }} ms
          </span>
          <span v-if="stateOf(check.key).requestId" class="check__rid">
            request_id：{{ stateOf(check.key).requestId }}
          </span>
        </div>
        <p v-if="stateOf(check.key).detail" class="check__detail">
          {{ stateOf(check.key).detail }}
        </p>
        <button
          type="button"
          class="button is-ghost"
          :disabled="running === check.key"
          @click="run(check.key)"
        >
          {{ running === check.key ? '运行中' : '运行' }}
        </button>
      </li>
    </ul>

    <p class="pane__title gap">服务器侧签名模板</p>
    <pre class="snippet">{{ curlTemplate }}</pre>
    <button type="button" class="button is-ghost" @click="copyTemplate">复制模板</button>
  </div>
</template>

<style scoped>
.hint {
  margin: 0 0 14px;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.inline {
  max-width: 340px;
  margin-bottom: 16px;
}

.checks {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.check {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 8px 12px;
  padding: 12px 14px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.check.is-pass {
  border-color: var(--up-border);
}

.check.is-fail {
  border-color: var(--down-border);
}

.check__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.check__how {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.check__meta {
  display: flex;
  gap: 10px;
  align-items: center;
  color: var(--ink-3);
  font-size: 11px;
}

.check__status {
  color: var(--ink-1);
  font-weight: 600;
}

.check__rid {
  font-family: var(--font-mono, monospace);
}

.check__detail,
.check > .button {
  grid-column: 1 / -1;
  margin: 0;
}

.check__detail {
  color: var(--ink-2);
  font-size: var(--text-label);
}

.snippet {
  padding: 12px 14px;
  overflow-x: auto;
  color: var(--ink-1);
  font-size: 12px;
  line-height: 1.6;
  background: var(--shell-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.gap {
  margin-top: 24px;
}
</style>
