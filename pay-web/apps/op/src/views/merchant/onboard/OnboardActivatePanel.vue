<script setup lang="ts">
import { computed, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import {
  activateSp,
  prerequisiteGaps,
  prerequisitesPassed,
  type OnboardPrerequisites,
  type SpOnboardResult
} from '@/api/sp-onboard'

/**
 * ⑥ 置启用（需求 §5.1 A 路径最后一步）。
 *
 * 两重门都必须在按钮**之前**说清，而不是点了才报错：
 * 1. 前置三件齐备（缺哪件逐项点名）；
 * 2. 已分配至少一个渠道。
 *
 * 服务端（fixtures）也会拒——前端禁用只是提前告知，不能替代后端校验。
 * 这与"前端拦了就不必后端拦"是两件事：前端拦的是误操作，后端拦的是绕过。
 */
const props = defineProps<{
  spNo: string
  prerequisites: OnboardPrerequisites
  channelCount: number
  activated: boolean
  readonly: boolean
}>()

const emit = defineEmits<{ done: [result: SpOnboardResult] }>()

const error = ref('')
const busy = ref(false)

const gaps = computed(() => {
  const list = [...prerequisiteGaps(props.prerequisites)]
  if (props.channelCount === 0) list.push('未分配渠道')
  return list
})

const ready = computed(
  () => prerequisitesPassed(props.prerequisites) && props.channelCount > 0
)

async function submit(): Promise<void> {
  error.value = ''
  busy.value = true
  try {
    emit('done', await activateSp(props.spNo, createIdempotencyKey()))
  } catch (caught) {
    error.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="activate">
    <p v-if="activated" class="activate__ok">
      已置启用。现在可以代客进件了：服务商登录后可建商户、分配号源、查看分润与结算。
    </p>

    <template v-else>
      <p v-if="ready" class="activate__ready">
        前置三件齐备且已分配 {{ channelCount }} 个渠道，可以置启用。
        <strong>置启用是最后一扇门</strong>：此后该服务商可以建商户并开始产生真实交易。
      </p>
      <div v-else class="activate__blocked">
        <p class="activate__blocked-title">还不能置启用</p>
        <ul class="activate__gaps">
          <li v-for="item in gaps" :key="item">{{ item }}</li>
        </ul>
        <p class="activate__blocked-hint">
          当前状态：服务商<strong>可以登录，但不能代客进件</strong>。
          {{ gaps.length > 0 ? '补齐上面各项后才能启用。' : '' }}
        </p>
      </div>

      <p v-if="error" class="activate__error" role="alert">{{ error }}</p>

      <div class="activate__actions">
        <button
          type="button"
          class="activate__primary"
          :disabled="!ready || busy || readonly"
          :aria-describedby="ready ? undefined : 'activate-blocked-reason'"
          @click="submit"
        >
          {{ busy ? '处理中' : '置启用' }}
        </button>
        <span v-if="!ready" id="activate-blocked-reason" class="activate__hint">
          按钮不可点的原因见上方缺口清单，不是权限问题。
        </span>
      </div>
    </template>
  </div>
</template>

<style scoped>
.activate__ok {
  padding: 10px 12px;
  margin: 0;
  color: var(--up);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--up-soft);
  border: 1px solid var(--up-border);
  border-radius: var(--radius-sm);
}

.activate__ready {
  padding: 10px 12px;
  margin: 0 0 var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.activate__blocked {
  padding: 10px 12px;
  margin-bottom: var(--space-3);
  background: var(--warn-soft);
  border: 1px solid var(--warn-border);
  border-radius: var(--radius-sm);
}

.activate__blocked-title {
  margin: 0 0 6px;
  color: var(--warn);
  font-weight: 600;
  font-size: var(--text-body);
}

.activate__gaps {
  padding-left: 20px;
  margin: 0 0 6px;
  color: var(--warn);
  font-size: var(--text-body);
  line-height: 1.75;
}

.activate__blocked-hint {
  margin: 0;
  color: var(--ink-2);
  font-size: var(--text-label);
  line-height: 1.6;
}

.activate__error {
  padding: 10px 12px;
  margin: 0 0 var(--space-3);
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.activate__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
}

.activate__primary {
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

.activate__primary:disabled {
  background: var(--ink-4);
  cursor: not-allowed;
}

.activate__hint {
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
