<script setup lang="ts">
import { computed, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { approveSpOnboard, type SpOnboardResult } from '@/api/sp-onboard'

/**
 * ② 审核主体真实性与经营范围（需求 §5.1 A 路径第二步、§6.2 尽调口径）。
 *
 * 审核意见**必填且至少 2 字**，服务端也会拒（fixtures 里真的会拒绝）。
 * 为什么不是"可选备注"：需求 §6.2 纪律 1 要求"尽调结论必须留档可回溯——
 * 谁做的、依据哪些材料、结论是什么"。只有结论没有依据等于没有尽调，
 * 三个月后出了事没人能说清当时凭什么放行。
 *
 * 拒绝同样要填意见：拒绝而不写理由，服务商只会反复重提同一份材料。
 */
const props = defineProps<{
  spNo: string
  spName: string
  /** 已通过主体审核时不再显示表单，只显示结论。 */
  reviewed: boolean
  readonly: boolean
}>()

const emit = defineEmits<{ done: [result: SpOnboardResult] }>()

const comment = ref('')
const errors = ref<readonly string[]>([])
const busy = ref<'approve' | 'reject' | ''>('')

const COMMENT_MIN = 2

const canSubmit = computed(() => comment.value.trim().length >= COMMENT_MIN)

async function submit(approved: boolean): Promise<void> {
  errors.value = []
  if (!canSubmit.value) {
    errors.value = [
      `审核意见至少 ${COMMENT_MIN} 个字：留档要能说明依据，例如"执照与工商信息一致，经营范围含餐饮服务"或"法人证件影像模糊，需重新上传"`
    ]
    return
  }
  busy.value = approved ? 'approve' : 'reject'
  try {
    const result = await approveSpOnboard(
      { sp_no: props.spNo, approved, comment: comment.value.trim() },
      createIdempotencyKey()
    )
    emit('done', result)
  } catch (caught) {
    errors.value = [describeRequestError(caught)]
  } finally {
    busy.value = ''
  }
}
</script>

<template>
  <div class="review">
    <p v-if="reviewed" class="review__done">
      主体审核已通过（{{ spName }}）。真实性核验与经营范围判定已留档，可在服务商档案中回溯依据。
    </p>

    <template v-else>
      <p class="review__note">
        审核两件事：<strong>主体真实性</strong>（执照、法人证件、对公账户三者主体一致）与
        <strong>经营范围</strong>（后续申报类目必须落在执照经营范围内）。
        结论与依据一并留档，缺失依据的通过等于没有尽调。
      </p>

      <label class="field">
        <span>审核意见 *（至少 {{ COMMENT_MIN }} 个字）</span>
        <textarea
          v-model="comment"
          placeholder="例：执照与工商信息一致，经营范围含『餐饮服务』，对公账户名与主体一致；法人证件清晰。"
        />
      </label>

      <ul v-if="errors.length > 0" class="review__errors" role="alert">
        <li v-for="item in errors" :key="item">{{ item }}</li>
      </ul>

      <div class="review__actions">
        <button
          type="button"
          class="review__primary"
          :disabled="!canSubmit || busy !== '' || readonly"
          @click="submit(true)"
        >
          {{ busy === 'approve' ? '提交中' : '通过审核' }}
        </button>
        <button
          type="button"
          class="review__danger"
          :disabled="!canSubmit || busy !== '' || readonly"
          @click="submit(false)"
        >
          {{ busy === 'reject' ? '提交中' : '驳回' }}
        </button>
        <span v-if="!canSubmit" class="review__hint">
          意见未填前两个按钮都不可点——不是限制操作，是留档必需。
        </span>
      </div>
    </template>
  </div>
</template>

<style scoped>
.review__note {
  padding: 10px 12px;
  margin: 0 0 var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.review__note strong {
  color: var(--ink-1);
}

.review__done {
  padding: 10px 12px;
  margin: 0;
  color: var(--up);
  font-size: var(--text-body);
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-sm);
}

.review__errors {
  padding: 10px 12px 10px 28px;
  margin: var(--space-3) 0 0;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.review__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  margin-top: var(--space-3);
}

.review__primary,
.review__danger {
  height: 34px;
  padding: 0 18px;
  font-family: inherit;
  font-size: var(--text-body);
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.review__primary {
  color: var(--on-accent);
  background: var(--accent);
}

.review__danger {
  color: var(--down);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
}

.review__primary:disabled,
.review__danger:disabled {
  color: var(--ink-4);
  background: var(--panel-2);
  border-color: var(--border);
  cursor: not-allowed;
}

.review__hint {
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
