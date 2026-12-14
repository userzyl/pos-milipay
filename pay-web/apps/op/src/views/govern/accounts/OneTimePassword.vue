<script setup lang="ts">
import { ref } from 'vue'
import { ONE_TIME_PASSWORD_NOTICE } from './account-options'

/**
 * 一次性密码展示（需求 §3.11、F-14）。
 *
 * 「只显示一次」不是一个提示语，是一个**界面约束**，所以单独成组件：
 * - 密码默认以掩码显示，需主动"显示"；避免截图/投屏/旁人扫一眼就泄露；
 * - 关闭按钮旁写明"关闭后无法再次查看"，让人在关之前先决定要不要转交；
 * - 不提供复制到剪贴板的按钮——剪贴板会留在系统历史里，
 *   而这段文本存在的目的是"当面或安全渠道转交"，不是"粘到聊天窗口"。
 */
const props = defineProps<{
  /** 场景：重置密码 / 新建账号的初始密码。文案不同，风险相同。 */
  scene: 'reset' | 'initial'
  accountLabel: string
  password: string
  note?: string
}>()

const emit = defineEmits<{ close: [] }>()

const revealed = ref(false)

const TITLE: Readonly<Record<'reset' | 'initial', string>> = {
  reset: '密码已重置',
  initial: '账号已创建'
}
</script>

<template>
  <section class="otp" role="alertdialog" aria-labelledby="otp-title" aria-describedby="otp-note">
    <header class="otp__head">
      <span class="otp__glyph" aria-hidden="true">!</span>
      <div>
        <h3 id="otp-title" class="otp__title">{{ TITLE[scene] }}：请立即转交下面这串密码</h3>
        <p class="otp__subject">{{ accountLabel }}</p>
      </div>
    </header>

    <div class="otp__box">
      <code class="otp__value" :class="{ 'is-hidden': !revealed }">
        {{ revealed ? password : '••••••••••••' }}
      </code>
      <button
        type="button"
        class="otp__toggle"
        :aria-pressed="revealed"
        @click="revealed = !revealed"
      >
        {{ revealed ? '隐藏' : '显示密码' }}
      </button>
    </div>

    <p id="otp-note" class="otp__notice">{{ ONE_TIME_PASSWORD_NOTICE }}</p>
    <p v-if="props.note" class="otp__extra">{{ props.note }}</p>

    <div class="otp__actions">
      <button type="button" class="otp__close" @click="emit('close')">
        我已转交，关闭（关闭后不可再查看）
      </button>
    </div>
  </section>
</template>

<style scoped>
.otp {
  padding: 16px 18px;
  margin-bottom: var(--space-3);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-md);
}

.otp__head {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--warn-border);
}

.otp__glyph {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  color: var(--warn);
  font-weight: 700;
  font-size: 13px;
  background: var(--bg);
  border-radius: var(--radius-pill);
}

.otp__title {
  margin: 0;
  color: var(--warn);
  font-weight: 600;
  font-size: var(--text-body);
}

.otp__subject {
  margin: 2px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}

.otp__box {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  padding: var(--space-3) 0;
}

.otp__value {
  flex: 1;
  padding: 8px 12px;
  color: var(--ink-1);
  font-family: ui-monospace, 'Cascadia Mono', Menlo, monospace;
  font-size: 16px;
  letter-spacing: 0.08em;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
}

.otp__value.is-hidden {
  color: var(--ink-4);
  letter-spacing: 0.14em;
}

.otp__toggle {
  flex: 0 0 auto;
  height: 30px;
  padding: 0 12px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.otp__toggle:hover {
  color: var(--accent);
  border-color: var(--accent);
}

.otp__notice {
  margin: 0;
  color: var(--warn);
  font-size: var(--text-label);
  line-height: 1.75;
}

.otp__extra {
  margin: var(--space-2) 0 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.7;
}

.otp__actions {
  margin-top: var(--space-3);
}

.otp__close {
  height: 32px;
  padding: 0 16px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-body);
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.otp__close:hover {
  color: var(--accent);
  border-color: var(--accent);
}
</style>
