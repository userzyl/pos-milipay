<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import {
  prerequisiteGaps,
  prerequisitesPassed,
  saveSpPrerequisites,
  type OnboardPrerequisites,
  type SpOnboardResult
} from '@/api/sp-onboard'

/**
 * ⑤ 开通前置三件（需求 §5.1「开通前置三件」）。
 *
 * 这三件是**硬门，不是提示**：缺任一件服务商可登录但**不能代客进件**。
 * "能登录不能干活"是刻意设计——让它先把该签的签完，而不是先跑起来再补合同。
 *
 * 界面纪律：缺口必须**逐项点名**（用 `prerequisiteGaps()`），不能一句"前置未齐"。
 * 商务要知道去催哪一份文件；合并成一句话会让它反复来问。
 */
const props = defineProps<{
  spNo: string
  value: OnboardPrerequisites
  readonly: boolean
}>()

const emit = defineEmits<{ done: [result: SpOnboardResult] }>()

const form = reactive<OnboardPrerequisites>({ ...props.value })
const errors = ref<readonly string[]>([])
const busy = ref(false)

/** 及时反映勾选后的缺口，避免"点了保存才发现还差一件"。 */
const gaps = computed(() => prerequisiteGaps(form))
const passed = computed(() => prerequisitesPassed(form))

const FIELDS = [
  {
    key: 'contract_effective' as const,
    label: '合同已生效',
    hint: '含服务商合作合同的电子签署与生效期；未生效不得新增商户'
  },
  {
    key: 'rate_confirm_effective' as const,
    label: '费率确认书已生效',
    hint: '费率确认书单独签署；只签主合同不签确认书，费率无依据'
  },
  {
    key: 'deposit_rule_configured' as const,
    label: '保证金应缴规则已配置',
    hint: '应缴规则决定了能否新增商户：实缴 ≥ 应缴才放行'
  }
]

async function submit(): Promise<void> {
  errors.value = []
  busy.value = true
  try {
    const result = await saveSpPrerequisites(
      {
        sp_no: props.spNo,
        contract_effective: form.contract_effective,
        rate_confirm_effective: form.rate_confirm_effective,
        deposit_rule_configured: form.deposit_rule_configured
      },
      createIdempotencyKey()
    )
    emit('done', result)
  } catch (caught) {
    errors.value = [describeRequestError(caught)]
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="prereq">
    <p class="prereq__note">
      三件齐备才能<strong>代客进件</strong>。缺任一件时服务商仍可登录、可看数据，
      但不能建商户——这样它必须先签完约，而不是先跑起来再补合同。
    </p>

    <div class="prereq__list">
      <label v-for="item in FIELDS" :key="item.key" class="prereq__item">
        <input v-model="form[item.key]" type="checkbox" :disabled="readonly" />
        <span class="prereq__body">
          <span class="prereq__label">{{ item.label }}</span>
          <span class="prereq__hint">{{ item.hint }}</span>
        </span>
      </label>
    </div>

    <p v-if="passed" class="prereq__ok">三件已齐备，可以进入下一步「置启用」。</p>
    <p v-else class="prereq__gap">
      仍缺 {{ gaps.length }} 项：<strong>{{ gaps.join('、') }}</strong>。
      补齐后才能置启用；在此之前服务商可登录但不能代客进件。
    </p>

    <ul v-if="errors.length > 0" class="prereq__error" role="alert">
      <li v-for="item in errors" :key="item">{{ item }}</li>
    </ul>

    <div class="prereq__actions">
      <button type="button" class="prereq__primary" :disabled="busy || readonly" @click="submit">
        {{ busy ? '保存中' : '保存前置' }}
      </button>
      <span class="prereq__foot">保存即写入服务商档案，置启用会以此为准做校验。</span>
    </div>
  </div>
</template>

<style scoped>
.prereq__note {
  padding: 10px 12px;
  margin: 0 0 var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-body);
  line-height: 1.7;
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}

.prereq__note strong {
  color: var(--ink-1);
}

.prereq__list {
  display: grid;
  gap: var(--space-2);
}

.prereq__item {
  display: flex;
  gap: var(--space-2);
  align-items: flex-start;
  padding: 10px 12px;
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.prereq__item input {
  margin-top: 3px;
}

.prereq__body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.prereq__label {
  color: var(--ink-1);
  font-weight: 500;
  font-size: var(--text-body);
}

.prereq__hint {
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.55;
}

.prereq__ok,
.prereq__gap {
  padding: 10px 12px;
  margin: var(--space-3) 0 0;
  font-size: var(--text-body);
  line-height: 1.7;
  border: 1px solid;
  border-radius: var(--radius-sm);
}

.prereq__ok {
  color: var(--up);
  background: var(--up-soft);
  border-color: var(--up-border);
}

.prereq__gap {
  color: var(--warn);
  background: var(--warn-soft);
  border-color: var(--warn-border);
}

.prereq__error {
  padding: 10px 12px 10px 28px;
  margin: var(--space-3) 0 0;
  color: var(--down);
  font-size: var(--text-body);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
}

.prereq__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: center;
  margin-top: var(--space-4);
}

.prereq__primary {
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

.prereq__primary:disabled {
  background: var(--ink-4);
  cursor: not-allowed;
}

.prereq__foot {
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
