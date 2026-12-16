<script setup lang="ts">
import { computed, ref } from 'vue'
import { describeRequestError } from '@pos-web/shared'
import { PayModal } from '@pos-web/ui'
import { fetchIntegrationParams, type IntegrationParam, type ParamChangeResult } from '@/api/integration'
import IntegrationParamList from './IntegrationParamList.vue'
import IntegrationParamForm from './IntegrationParamForm.vue'

/**
 * 号源接入参数（需求 §4.10.1、§4.13.7）。
 *
 * 组件只做两件事：拉参数 + 把"只读"与"变更走审批"这两种态度摆在同一张卡里。
 * 页面上**没有保存按钮**：服务端恒回 `readonly: true`，运营不能手改生产接口路径；
 * 变更只能提交审批，回包是 `PENDING_APPROVAL`，所以文案只写"已提交审批"。
 */
const props = defineProps<{ sourceNo: string; canWrite: boolean }>()
const emit = defineEmits<{ submitted: [result: ParamChangeResult] }>()

const param = ref<IntegrationParam | null>(null)
const loading = ref(false)
const errorMessage = ref('')
const busy = ref(false)
const showForm = ref(false)

const hasSource = computed(() => props.sourceNo.length > 0)

async function load(): Promise<void> {
  if (!hasSource.value) {
    param.value = null
    return
  }
  loading.value = true
  errorMessage.value = ''
  try {
    param.value = await fetchIntegrationParams(props.sourceNo)
  } catch (caught) {
    param.value = null
    errorMessage.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

function onSubmitted(result: ParamChangeResult): void {
  showForm.value = false
  emit('submitted', result)
  // 回包是「待审批」不是新配置：重新拉一次拿到的是**未生效**的旧值，正是要让人看见的事实。
  void load()
}

defineExpose({ load })
</script>

<template>
  <section class="param" aria-label="接口配置">
    <header class="param__head">
      <div>
        <h2 class="param__title">接入参数（只读）</h2>
        <p class="param__hint">
          配置<strong>只读</strong>：运营不能直接改生产接口路径。变更须提交审批，审批通过且沙箱连通性自检
          通过后才生效；密钥与证书<strong>只回掩码</strong>，明文既不回传也不回显。
        </p>
      </div>
      <div class="param__actions">
        <button type="button" class="button is-ghost" :disabled="loading || !hasSource" @click="load">
          {{ loading ? '刷新中' : '刷新' }}
        </button>
        <button v-if="canWrite && param" type="button" class="button" @click="showForm = !showForm">
          {{ showForm ? '收起' : '提交变更审批' }}
        </button>
      </div>
    </header>

    <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>
    <p v-else-if="!hasSource" class="param__idle">
      尚未选择号源。接入参数按号源维护：先在上方选择号源，才能看到该号源的实时配置与版本。
    </p>
    <p v-else-if="loading && !param" class="param__idle">正在读取接入参数…</p>

    <IntegrationParamList v-if="param" :param="param" />

    <PayModal
      :open="Boolean(showForm && canWrite && param)"
      title="提交配置变更审批"
      width="lg"
      @close="showForm = false"
    >
      <IntegrationParamForm
        v-if="param"
        :param="param"
        :busy="busy"
        @busy-change="busy = $event"
        @submitted="onSubmitted"
        @cancel="showForm = false"
      />
    </PayModal>
  </section>
</template>

<style scoped>
.param {
  padding: var(--space-4) var(--space-5);
  margin-bottom: var(--space-4);
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
}

.param__head {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
  align-items: start;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.param__title {
  margin: 0 0 var(--space-1);
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-section);
}

.param__hint {
  max-width: 720px;
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.param__hint strong {
  color: var(--ink-2);
  font-weight: 600;
}

.param__actions {
  display: flex;
  gap: var(--space-2);
}

.param__idle {
  padding: var(--space-3);
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  background: var(--panel-2);
  border-radius: var(--radius-sm);
}
</style>
