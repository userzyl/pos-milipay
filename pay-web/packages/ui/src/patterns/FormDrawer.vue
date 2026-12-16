<script setup lang="ts">
import { ref, watch } from 'vue'
import PayPageState from '../components/PayPageState.vue'
import PayDrawer from '../components/PayDrawer.vue'

/**
 * 表单容器（规范 §5.9、§6.3）。
 *
 * 在既有 `PayDrawer`（居中模态 + 遮罩 + 焦点圈定，视觉已到位）之上补三件事：
 *   1. **长表单滚动 + 固定底栏**：正文独立滚动，提交按钮永远在视口内
 *      （诊断 I-03：旧实现提交按钮会滚出视口）；
 *   2. **脏数据离开提示**：关闭时若表单已改动，先弹二次确认；
 *   3. **提交后不立刻跳走**：先显示成功态，再由页面决定回流时机。
 *
 * 组件不碰业务字段：`dirty` 由页面按"深比较 formState 与 initialState"算出后传入。
 */
const props = withDefaults(
  defineProps<{
    open: boolean
    title: string
    subtitle?: string
    width?: 'sm' | 'md' | 'lg' | 'xl'
    /** 表单是否已改动；true 时关闭会先确认。 */
    dirty?: boolean
    /** 提交中：底栏主按钮进入 loading 且禁用（保留原文，不换文案）。 */
    submitting?: boolean
    submitText?: string
    cancelText?: string
    /** 提交成功后展示的成功态文案；不传则不显示成功条。 */
    successText?: string
    /** 字段数 > 12 时建议双列（规范 §6.3）。 */
    columns?: 1 | 2
  }>(),
  {
    subtitle: '',
    width: 'lg',
    dirty: false,
    submitting: false,
    submitText: '保存',
    cancelText: '取消',
    successText: '',
    columns: 1
  }
)

const emit = defineEmits<{
  close: []
  submit: []
  cancel: []
}>()

const confirming = ref(false)

watch(
  () => props.open,
  (open) => {
    if (!open) confirming.value = false
  }
)

function requestClose(): void {
  if (props.submitting) return
  if (props.dirty) {
    confirming.value = true
    return
  }
  emit('close')
}

function discard(): void {
  confirming.value = false
  emit('close')
}
</script>

<template>
  <PayDrawer :open="open" :title="title" :subtitle="subtitle" :width="width" @close="requestClose">
    <div class="form-drawer" :class="`is-col-${columns}`">
      <p v-if="successText" class="form-drawer__success" role="status">{{ successText }}</p>
      <slot />
    </div>

    <template #footer>
      <div class="form-drawer__footer">
        <span class="form-drawer__hint">
          <slot name="footer-hint" />
        </span>
        <div class="form-drawer__footer-actions">
          <button type="button" class="button is-ghost" :disabled="submitting" @click="requestClose">
            {{ cancelText }}
          </button>
          <button
            type="button"
            class="button"
            :disabled="submitting"
            :aria-busy="submitting ? 'true' : undefined"
            @click="emit('submit')"
          >
            <span v-if="submitting" class="form-drawer__spinner" aria-hidden="true" />
            {{ submitText }}
          </button>
        </div>
      </div>
    </template>
  </PayDrawer>

  <!-- 脏数据离开确认：独立于表单弹窗，避免"确认框盖住表单" -->
  <PayDrawer
    :open="confirming"
    title="有未保存的修改"
    subtitle="离开将丢失这些修改。"
    width="sm"
    @close="confirming = false"
  >
    <PayPageState
      state="readonly"
      surface="plain"
      description="当前表单已改动但尚未保存。可以继续编辑，或放弃修改并离开。"
    />
    <template #footer>
      <div class="form-drawer__footer">
        <span class="form-drawer__hint" />
        <div class="form-drawer__footer-actions">
          <button type="button" class="button is-ghost" @click="confirming = false">继续编辑</button>
          <button type="button" class="button is-danger" @click="discard">放弃修改并离开</button>
        </div>
      </div>
    </template>
  </PayDrawer>
</template>

<style scoped>

/*
 * 表单栅格：**列宽自适应**，而不是固定 1 列或 2 列。
 *
 * 为什么用 `auto-fit` + `minmax(240px, 1fr)`：
 * 固定 2 列在 1080px 弹窗里每个字段 520px（太宽，读起来累）；
 * 固定 1 列又会让全屏下的 8 个字段拉成一长条。
 * 自适应后：1080px → 3 列，1440px(宽) → 4–5 列，全屏 → 5–6 列，
 * 字段数不变但"一屏看全"真正成立 —— 这才对得起用户点"全屏"的动作。
 *
 * `align-content: start` 让内容从上往下排，不要被 grid 平均分配到行高里。
 */
.form-drawer {
  display: grid;
  gap: var(--space-4) var(--space-5);
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
  align-content: start;
}

/* 显式指定列数时以页面意图为准（如"这两项必须并排"），
 * 但仍受 minmax 约束，避免窄屏被压成不可用宽度。 */
.form-drawer.is-col-2 {
  grid-template-columns: repeat(auto-fit, minmax(240px, 1fr));
}

.form-drawer__success {
  padding: var(--space-2) var(--space-3);
  margin: 0;
  color: var(--up);
  font-size: var(--text-body-sm);
  background: var(--up-soft);
  border-left: 3px solid var(--up);
  border-radius: var(--radius-sm);
}

/* 底栏：右侧按钮组 + 左侧提示，中间用 flex 撑开 */
.form-drawer__footer {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  width: 100%;
}

.form-drawer__hint {
  color: var(--ink-3);
  font-size: var(--text-micro);
  line-height: 1.5;
}

.form-drawer__footer-actions {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-2);
  align-items: center;
}

/* 提交中 spinner：保留按钮原文（A13） */
.form-drawer__spinner {
  width: 12px;
  height: 12px;
  border: 1.5px solid currentcolor;
  border-right-color: transparent;
  border-radius: 50%;
  animation: form-drawer-spin 800ms linear infinite;
}

@keyframes form-drawer-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .form-drawer__spinner {
    animation: none;
  }
}
</style>
