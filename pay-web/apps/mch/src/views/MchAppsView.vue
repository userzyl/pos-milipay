<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import { PayPageState, PayTabs, type PayTabItem } from '@pos-web/ui'
import { fetchMchApps, type MchAppRow } from '@/api/mch'
import { session } from '@/stores/instance'
import AppListPanel from './apps/AppListPanel.vue'
import AppConfigPanel from './apps/AppConfigPanel.vue'
import AppCheckPanel from './apps/AppCheckPanel.vue'
import AppDocPanel from './apps/AppDocPanel.vue'

/**
 * P-MC-09 应用与对接（mch.app.read）——08 §4.1 的四个子页一处看全：
 * 应用列表 / 对接配置 / 接入自检 / 文档与 SDK。
 *
 * 无权限的页签不渲染；页面边界：不出现通道密钥、证书、成本与路由规则。
 */
const auth = session().auth
const canPage = auth.can('mch.app.read')

type TabKey = 'list' | 'config' | 'check' | 'doc'

interface TabDef {
  readonly key: TabKey
  readonly label: string
  readonly code: string
}

const TAB_DEFS: readonly TabDef[] = [
  { key: 'list', label: '应用列表', code: 'mch.app.read' },
  { key: 'config', label: '对接配置', code: 'mch.app.write' },
  { key: 'check', label: '接入自检', code: 'mch.app.read' },
  { key: 'doc', label: '文档与 SDK', code: 'mch.app.read' }
]

const tabs = computed<readonly TabDef[]>(() => TAB_DEFS.filter((tab) => auth.can(tab.code)))
const tabItems = computed<readonly PayTabItem[]>(() =>
  tabs.value.map((tab) => ({ key: tab.key, label: tab.label }))
)
const activeTab = ref<TabKey>(tabs.value[0]?.key ?? 'list')

const { rows, status, errorMessage, load } = useList<MchAppRow>(fetchMchApps)

function reload(): void {
  void load()
}

onMounted(() => {
  if (canPage) void load()
})
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">应用与对接</h1>
        <p class="page__hint">
          应用、回调与白名单、自检、文档四处一处看全；密钥只显末 4 位，页面不保存明文。
        </p>
      </div>
    </header>

    <PayPageState
      v-if="!canPage"
      state="forbidden"
      description="当前账号没有应用与对接的查看权限"
    />

    <template v-else>
      <PayTabs
        v-if="tabs.length > 1"
        v-model="activeTab"
        :items="tabItems"
        label="应用与对接子页"
      />

      <AppListPanel
        v-if="activeTab === 'list'"
        :rows="rows"
        :status="status"
        :error-message="errorMessage"
        @reload="reload"
      />
      <AppConfigPanel v-else-if="activeTab === 'config'" :apps="rows" />
      <AppCheckPanel v-else-if="activeTab === 'check'" :apps="rows" />
      <AppDocPanel v-else />
    </template>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 8px;
}
</style>
