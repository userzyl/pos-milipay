<script setup lang="ts">
import { PayDrawer, PayExportTask } from '@pos-web/ui'
import { useExportTask } from '@/composables/useExportTask'
import { session } from '@/stores/instance'

/** 商户端导出按钮：无权限或只读会话不渲染。 */
const props = withDefaults(
  defineProps<{
    path: string
    permission: string
    exportType: string
    label?: string
    query?: Readonly<Record<string, string | undefined>>
  }>(),
  {
    label: '导出',
    query: undefined
  }
)

const auth = session().auth
const allowed = auth.can(props.permission) && auth.readonly !== true

const { items, open, error, timedOut, downloading, submit, download } = useExportTask()

function run(): void {
  void submit(props.path, props.query)
}
</script>

<template>
  <button v-if="allowed" type="button" class="button is-ghost" @click="run">
    {{ label }}
  </button>

  <PayDrawer
    :open="open"
    title="导出任务"
    :subtitle="`${exportType}：生成后可下载 CSV，关闭抽屉不影响生成`"
    @close="open = false"
  >
    <p v-if="error" class="page__error" role="alert">{{ error }}</p>
    <p v-if="timedOut" class="page__info">
      超过 60 秒仍在生成，可稍后重新提交或到任务列表查看；不会自动判失败。
    </p>
    <PayExportTask :tasks="items" @download="download" />
    <p v-if="downloading" class="drawer-note">正在下载</p>
  </PayDrawer>
</template>

<style scoped>
.drawer-note {
  margin: 10px 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
}
</style>
