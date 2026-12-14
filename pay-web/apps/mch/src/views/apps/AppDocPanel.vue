<script setup lang="ts">
import { computed, ref } from 'vue'
import { actionForCode, parseErrorCode } from '@pos-web/shared'

/**
 * 子页四：文档与 SDK（08 §4.1 表四）。
 *
 * 只放对外可公开的内容：接入步骤、签名规范、示例、错误码规则与 OpenAPI 快照；
 * 内部实现、其他商户数据一律不出现。
 */
const code = ref('')
const parts = computed(() => parseErrorCode(code.value))
const action = computed(() => (parts.value ? actionForCode(code.value) : ''))

const TYPE_TEXT: Readonly<Record<string, string>> = {
  '1': '参数错误：检查字段与格式，改完可重试',
  '2': '业务规则拒绝：按文案调整，不要原样重试',
  '3': '权限拒绝：确认应用状态、IP 白名单与场景权限',
  '4': '上游错误：可换支付方式或稍后重试',
  '5': '系统错误：带 request_id 联系平台'
}

const RETRY_TEXT: Readonly<Record<string, string>> = {
  '0': '不可重试',
  '1': '可重试（同参数退避后重试）',
  '2': '需人工处理'
}

const ACTION_TEXT: Readonly<Record<string, string>> = {
  RETRY: '建议自动重试一次',
  SWITCH_PAYMENT_METHOD: '建议引导用户换支付方式',
  CONTACT_SUPPORT: '建议带 request_id 联系支持',
  NONE: '按错误码文案处理'
}

const curl = `# 1) 免签探活
curl -sS https://<平台域名>/v1/helper/ping

# 2) 带签名下单（示例路径，字段见 OpenAPI）
curl -sS https://<平台域名>/v1/trade/pay \\
  -H 'Content-Type: application/json' \\
  -H 'X-App-Id: <app_id>' \\
  -H 'X-Timestamp: <秒级时间戳>' \\
  -H 'X-Nonce: <32 位随机串>' \\
  -H 'X-Signature: <HMAC_SHA256(app_id+timestamp+nonce+method+path+body)>' \\
  -d '{"out_trade_no":"T1001","amount":1,"scene_code":"B_SCAN"}'`

const nodeSample = `import crypto from 'node:crypto'

const canonical = [appId, timestamp, nonce, method, path, body ?? ''].join('\\n')
const signature = crypto.createHmac('sha256', secretKey).update(canonical).digest('hex')
// 请求头：X-App-Id / X-Timestamp / X-Nonce / X-Signature`
</script>

<template>
  <div class="docs">
    <p class="pane__title">接入四步</p>
    <ol class="steps">
      <li>在「应用列表」新建应用，记下只显示一次的应用密钥。</li>
      <li>在「对接配置」保存 HTTPS 回调与来源 IP 白名单（为空即拒绝）。</li>
      <li>用 GET /v1/helper/ping 确认网络通，再用自己的密钥做 POST 签名探活。</li>
      <li>沙箱走通首笔后切生产；失败带 request_id 提单。</li>
    </ol>

    <p class="pane__title gap">签名规范</p>
    <p class="hint">
      本轮固定 HMAC_SHA256；待签串按 app_id、秒级时间戳、随机串、方法、路径、原样 body 顺序拼接，用
      应用密钥做 HMAC 后取小写十六进制。RSA2 是扩展位，页面不提供公钥上传与下载。
    </p>
    <pre class="snippet">{{ curl }}</pre>
    <pre class="snippet">{{ nodeSample }}</pre>

    <p class="pane__title gap">错误码查询</p>
    <p class="hint">
      8 位四段：域 2 位 + 类型 1 位 + 可重试 1 位 + 序号 4 位。输入码即解释，不用背表。
    </p>
    <label class="field inline">
      <span>错误码</span>
      <input v-model="code" maxlength="8" placeholder="如 70300001" inputmode="numeric" />
    </label>
    <div v-if="parts" class="explain">
      <p><strong>域</strong>{{ parts.domain }}</p>
      <p><strong>类型</strong>{{ parts.type }} — {{ TYPE_TEXT[parts.type] ?? '未知类型位' }}</p>
      <p>
        <strong>可重试</strong>{{ parts.retryable }} — {{ RETRY_TEXT[parts.retryable] ?? '未知' }}
      </p>
      <p><strong>序号</strong>{{ parts.serial }}</p>
      <p><strong>建议动作</strong>{{ ACTION_TEXT[action] ?? '按错误码文案处理' }}</p>
    </div>
    <p v-else-if="code" class="page__error">不是 8 位数字错误码，检查是否抄漏了位</p>

    <p class="pane__title gap">OpenAPI 与 SDK</p>
    <ul class="links">
      <li>
        <a href="/openapi/v1.json" download="openapi-v1.json">下载 OpenAPI 快照（v1）</a>
        <span>由仓库 docs/openapi 同步，仅含对外接口；内部字段不导出。</span>
      </li>
      <li>
        <a href="/v1/helper/ping" target="_blank" rel="noopener">在浏览器里探活</a>
        <span>返回 pong 说明网络可达；不带应用信息。</span>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.docs {
  max-width: 880px;
}

.hint {
  margin: 0 0 12px;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.steps {
  padding-left: 20px;
  margin: 0;
  color: var(--ink-2);
  line-height: 1.9;
}

.snippet {
  padding: 12px 14px;
  margin: 0 0 12px;
  overflow-x: auto;
  color: var(--ink-1);
  font-size: 12px;
  line-height: 1.65;
  background: var(--shell-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.inline {
  max-width: 240px;
}

.explain {
  display: grid;
  gap: 4px;
  padding: 12px 14px;
  margin-top: 12px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.explain p {
  display: flex;
  gap: 10px;
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
}

.explain strong {
  min-width: 72px;
  color: var(--ink-1);
}

.links {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.links li {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.links a {
  color: var(--pay-color-primary);
  font-weight: 600;
}

.links span {
  color: var(--ink-3);
  font-size: var(--text-label);
}

.gap {
  margin-top: 24px;
}
</style>
