<script setup lang="ts">
import { computed, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { TRIAL_EXCLUDED, canConvertToPaid, convertTrial, type TrialStatus } from '@/api/partner-onboard'

/**
 * 试用能力边界与转正动作（需求 §5.1.1）。
 *
 * 能力边界必须**在试用期内一直可见**，不是只在注册页说一次。
 * 服务商在用满两周后最容易产生"我能不能先收一笔真钱"的念头，
 * 那时候点进来的就是这一页，理由必须还在这里。
 *
 * 转正按钮：四项不齐时**不可点**，并在旁边给出缺口清单。
 * 服务端（fixtures）同样会拒 —— 前端拦的是误操作，后端拦的是绕过。
 */
const props = defineProps<{
  status: TrialStatus
  readonly: boolean
  canConvert: boolean
}>()

const emit = defineEmits<{ converted: [note: string] }>()

const error = ref('')
const notice = ref('')
const busy = ref(false)

const ready = computed(() => canConvertToPaid(props.status.convert_requirements))

async function submit(): Promise<void> {
  error.value = ''
  notice.value = ''
  busy.value = true
  try {
    const result = await convertTrial(createIdempotencyKey())
    notice.value = result.note
    emit('converted', result.note)
  } catch (caught) {
    error.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="convert">
    <section class="convert__scope" aria-label="试用期能力边界">
      <h3 class="convert__scope-title">试用期能力边界</h3>
      <ul class="convert__scope-list">
        <li>
          <span class="convert__glyph is-no" aria-hidden="true">✕</span>
          <span>
            <strong>只能走沙箱</strong>：{{ status.sandbox_only ? '当前为沙箱环境，没有生产渠道号源' : '已开生产号源' }}。
            未签约主体真实收单会造成"钱到了但没有合同依据"，所以试用期不收真钱。
          </span>
        </li>
        <li>
          <span class="convert__glyph is-no" aria-hidden="true">✕</span>
          <span>
            不含 <strong>{{ TRIAL_EXCLUDED.join(' / ') }}</strong>：这三项依赖签约后的正式合同主体，
            试用期开放也无法合规对外提供服务。
          </span>
        </li>
        <li>
          <span class="convert__glyph is-no" aria-hidden="true">✕</span>
          <span>
            商户与号源有上限（当前 {{ status.merchant_count }}/{{ status.merchant_limit }} 个商户，
            {{ status.source_count }}/{{ status.source_limit }} 个号源），超出需转正。
          </span>
        </li>
        <li>
          <span class="convert__glyph is-yes" aria-hidden="true">✓</span>
          <span>
            沙箱可跑通完整链路：建试用商户、发起测试支付、查单、退款、对账。
            沙箱数据在转正后保留，可继续用于回归。
          </span>
        </li>
      </ul>
    </section>

    <section class="convert__action">
      <h3 class="convert__action-title">申请转正</h3>
      <p class="convert__action-note">
        转正后开生产号源，交易、对账、结算<strong>从零起算</strong>，不与沙箱混算。
        四项齐备是唯一条件，不接受"先转正后补合同"。
      </p>

      <p v-if="notice" class="convert__ok" role="status">{{ notice }}</p>
      <p v-if="error" class="convert__error" role="alert">{{ error }}</p>

      <div class="convert__buttons">
        <button
          v-if="canConvert"
          type="button"
          class="convert__primary"
          :disabled="!ready || busy || readonly"
          @click="submit"
        >
          {{ busy ? '提交中' : '申请转正' }}
        </button>
        <span v-else class="convert__hint">
          当前账号没有申请转正的权限，请联系服务商管理员办理。
        </span>
        <span v-if="canConvert && !ready" class="convert__hint">
          四项未齐备，按钮不可点：缺口见上方「转正四项」。
        </span>
      </div>
    </section>
  </div>
</template>

<style scoped>
.convert__scope,
.convert__action {
  padding: 16px 18px;
  margin-bottom: var(--space-3);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-1);
}

.convert__scope-title,
.convert__action-title {
  margin: 0 0 var(--space-2);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.convert__scope-list {
  display: grid;
  gap: var(--space-2);
  padding: 0;
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
  list-style: none;
}

.convert__scope-list li {
  display: flex;
  gap: var(--space-2);
  align-items: flex-start;
}

.convert__scope-list strong {
  color: var(--ink-1);
}

.convert__glyph {
  flex: 0 0 auto;
  margin-top: 1px;
  font-size: 12px;
}

.convert__glyph.is-no {
  color: var(--warn);
}

.convert__glyph.is-yes {
  color: var(--up);
}

.convert__action-note {
  margin: 0 0 var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.convert__action-note strong {
  color: var(--ink-2);
}

.convert__ok {
  padding: 10px 12px;
  margin: 0 0 var(--space-2);
  color: var(--up);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-sm);
}

.convert__error {
  padding: 10px 12px;
  margin: 0 0 var(--space-2);
  color: var(--down);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.convert__buttons {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
}

.convert__primary {
  height: 36px;
  padding: 0 20px;
  color: var(--on-accent);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--accent);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.convert__primary:disabled {
  background: var(--ink-4);
  cursor: not-allowed;
}

.convert__hint {
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
