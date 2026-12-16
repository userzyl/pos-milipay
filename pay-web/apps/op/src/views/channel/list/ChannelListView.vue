<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useList } from '@pos-web/access'
import {
  CrudPage,
  FormDrawer,
  PayQueryForm,
  PayPageState,
  PayStatStrip,
  type PayStatItem
} from '@pos-web/ui'
import { fetchChannels, type ChannelView } from '@/api/channel'
import { session } from '@/stores/instance'
import { useListFilter } from '@/composables/useListFilter'
import ExportButton from '@/components/ExportButton.vue'
import ChannelListPanel from '../ChannelListPanel.vue'
import ChannelCreateForm from '../edit/ChannelCreateForm.vue'
import ChannelEditForm from '../edit/ChannelEditForm.vue'
import { fetchChannelAdminList, type ChannelAdminView } from '@/api/channel-edit'
import { describeRequestError, statusLabel } from '@pos-web/shared'

/**
 * P-OP-01 渠道列表（独立页面）。
 *
 * 为什么从 `ChannelsView.vue` 拆出来：旧实现是"一个路由 + 5 个面板靠 `activeTab`
 * 切换"，等于一个 URL 塞 5 个功能。用户裁决「页内页签全部删除，功能只从侧栏进」后，
 * 每个功能必须是**独立路由 + 独立文件**：自己的数据获取、自己的标题、自己的五态、
 * 自己的权限判定，兄弟页之间不共享组件状态（共享的只有 api 层）。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canReadChannel = auth.can('channel.channel.read')
const canStatusChannel = auth.can('channel.channel.status') && !readonly

const { rows, status, errorMessage, load } = useList<ChannelView>(fetchChannels)
const notify = ref('')

/**
 * 状态筛选项。
 *
 * 数据的 status 有两套码并存（`ENABLED/ONLINE`、`DISABLED/OFFLINE`），
 * 所以这里列全，再用字典翻成中文 —— 下拉里不能出现英文码。
 */
const STATUS_OPTIONS = ['ENABLED', 'ONLINE', 'MAINTAIN', 'OFFLINE', 'DISABLED'] as const

/**
 * 列表筛选（关键字 + 状态）。
 *
 * 后端列表端点不接受筛选参数（`/v1/admin/channel/list` 全量返回），
 * 所以筛在页面内做 —— 抽成 `useListFilter` 后，13 个列表页共用同一套行为。
 */
const { state: filters, visible: visibleRows, clear: onReset } = useListFilter<ChannelView>(rows, {
  searchable: (row) => [row.channel_code, row.channel_name],
  statusOf: (row) => row.status,
  statusOptions: STATUS_OPTIONS
})

function onSearch(): void {
  /* 筛的是本地数据，无需重新请求；留着函数是为了与 PayQueryForm 的事件契约一致 */
}


/* ── 新建 / 编辑：标准 CRUD 表单弹窗 ─────────────────────────── */
const drawerOpen = ref(false)
const drawerMode = ref<'create' | 'edit'>('create')
const editRows = ref<readonly ChannelAdminView[]>([])
const editLoading = ref(false)
const editError = ref('')
const editNotice = ref('')
const editInitialCode = ref('')

const drawerTitle = computed(() => (drawerMode.value === 'create' ? '新建渠道' : '编辑渠道'))

/** 副标题按模式区分：新建讲"建档≠能收款"，编辑讲"哪些能改哪些不能"。 */
const drawerSubtitle = computed(() =>
  drawerMode.value === 'create'
    ? '建档不等于能收款：新建即「已下线」，需完成协议、号源、上线四要素与场景回执。'
    : '可改名称、维护窗口、默认成本版本、能力矩阵、状态码映射；渠道编码与类型创建后锁定。'
)

/*
 * 子表单的驱动句柄。
 * 两个表单各自持有自己的字段与校验，父级只负责"什么时候提交"——
 * 这样表单可在别处复用（如向导第 2 步），而按钮位置只有一处。
 */
const createFormRef = ref<{ submit: () => void; reset: () => void; busy?: boolean } | null>(null)
const editFormRef = ref<{ submit: () => void; reset: () => void; busy?: boolean } | null>(null)

/** 底栏"提交中"状态由当前活跃表单提供，避免父级再维护一份重复状态。 */
const formBusy = computed(() =>
  drawerMode.value === 'create'
    ? createFormRef.value?.busy === true
    : editFormRef.value?.busy === true
)

function submitDrawerForm(): void {
  if (drawerMode.value === 'create') createFormRef.value?.submit()
  else editFormRef.value?.submit()
}

function ensureEditRows(): void {
  if (editRows.value.length === 0 && !editLoading.value) void loadEditRows()
}

function openCreate(): void {
  drawerMode.value = 'create'
  editInitialCode.value = ''
  editNotice.value = ''
  drawerOpen.value = true
  ensureEditRows()
}

function openRowEdit(channelCode: string): void {
  drawerMode.value = 'edit'
  editInitialCode.value = channelCode
  editNotice.value = ''
  drawerOpen.value = true
  ensureEditRows()
}

async function loadEditRows(): Promise<void> {
  editLoading.value = true
  editError.value = ''
  try {
    editRows.value = await fetchChannelAdminList()
  } catch (caught) {
    editError.value = describeRequestError(caught)
  } finally {
    editLoading.value = false
  }
}

function onEditDone(message: string): void {
  editNotice.value = message
  drawerOpen.value = false
  void loadEditRows()
  void load()
}

/**
 * KPI 主辅层次（视觉规范 §1 P1、§8.4；诊断 §2.1）。
 *
 * 状态码归一（数据与字典不一致的既有缺陷）：列表接口返回 `ENABLED/DISABLED`，
 * 状态字典 `channel` 定义的是 `ONLINE/OFFLINE/MAINTAIN`。在页面层映射一次，
 * 不改后端契约、不改字典；未知码并入"离线 / 未知"一起计数，
 * 保证四格数字相加恒等于总数。
 */
const ENABLED_LIKE = new Set(['ENABLED', 'ONLINE'])
const DISABLED_LIKE = new Set(['DISABLED', 'OFFLINE'])

const stats = computed<readonly PayStatItem[]>(() => {
  const all = rows.value
  const online = all.filter((row) => ENABLED_LIKE.has(row.status)).length
  const maintain = all.filter((row) => row.status === 'MAINTAIN').length
  const offline = all.filter((row) => DISABLED_LIKE.has(row.status)).length
  const unknown = all.length - online - maintain - offline
  const adapterReady = all.filter((row) => row.adapter_ready === true).length
  return [
    {
      label: '渠道总数',
      value: String(all.length),
      unit: '个',
      hint: `已接入的全部渠道，其中 ${all.length - adapterReady} 个尚未实现适配器`
    },
    {
      label: '在线',
      value: String(online),
      unit: '个',
      tone: online > 0 ? 'up' : 'neutral',
      hint: '可对外收款，且至少有一个在线号源'
    },
    {
      label: '维护中',
      value: String(maintain),
      unit: '个',
      tone: maintain > 0 ? 'warn' : 'neutral',
      hint: '维护窗口内会把新交易导到其他渠道'
    },
    {
      label: unknown > 0 ? '离线 / 未知' : '离线',
      value: String(offline + unknown),
      unit: '个',
      tone: offline + unknown > 0 ? 'down' : 'neutral',
      hint: unknown > 0 ? `其中 ${unknown} 条为字典未收录的状态码` : '未上线，不参与路由'
    }
  ]
})

/** 次级内容带：回答"这页接下来该关注什么"。 */
const bandStats = computed(() => {
  const all = rows.value
  const noSource = all.filter((row) => (row.source_count ?? 0) === 0).length
  const noAdapter = all.filter((row) => row.adapter_ready !== true).length
  const lowSuccess = all.filter(
    (row) => row.success_rate_bp != null && row.success_rate_bp < 9900
  ).length
  return [
    {
      label: '号源为 0 的渠道',
      value: `${noSource} 个`,
      hint: '号源为 0 等于对外宣称能收款，但实际收不了'
    },
    {
      label: '未实现适配器',
      value: `${noAdapter} 个`,
      hint: '未实现适配器的渠道禁止新建号源（上线四要素之一）'
    },
    {
      label: '近 1h 成功率 < 99%',
      value: `${lowSuccess} 个`,
      hint: '低于 99% 需排查上游或号源健康度'
    }
  ]
})

onMounted(() => {
  void load()
})
</script>

<template>
  <CrudPage
    title="渠道列表"
    description="每个渠道通不通、还挂着几个号源。渠道出问题，下面所有商户都收不到钱。"
  >
    <template #actions>
      <ExportButton
        path="/v1/admin/channel/export"
        permission="channel.channel.export"
        export-type="渠道"
        label="导出渠道"
      />
      <button
        v-if="auth.can('channel.channel.create') && !readonly"
        type="button"
        class="button"
        @click="openCreate"
      >
        新建渠道
      </button>
    </template>

    <template #overview>
      <PayStatStrip :items="stats" label="渠道概览" />
    </template>

    <PayQueryForm :loading="status === 'loading'" @search="onSearch" @reset="onReset">
      <label class="field">
        <span>关键字</span>
        <input
          v-model="filters.keyword"
          type="search"
          placeholder="渠道编码或名称"
          aria-label="按渠道编码或名称搜索"
        />
      </label>
      <label class="field">
        <span>状态</span>
        <select v-model="filters.status" aria-label="按状态筛选">
          <option value="">全部状态</option>
          <option v-for="item in STATUS_OPTIONS" :key="item" :value="item">
            {{ statusLabel('channelStatus', item) }}
          </option>
        </select>
      </label>
    </PayQueryForm>

    <p v-if="notify" class="page__info" role="status">{{ notify }}</p>

    <PayPageState
      v-if="!canReadChannel"
      state="forbidden"
      description="当前账号没有渠道列表的读取权限"
    />
    <!--
      写操作结果提示（页面级，不随抽屉关闭而消失）。
      原实现把成功文案传给 FormDrawer 的 successText，而抽屉在同一次
      回调里立刻关闭 —— 结果是用户看不到任何反馈，不知道提交成没成功（实测）。
      放这里还有一个好处：提示条带下一步指引（配协议 → 建号源 → 上线四要素），
      用户关掉弹窗后仍能照着做。
    -->
    <p v-if="editNotice" class="channel-list__notice" role="status">
      <span class="channel-list__notice-text">{{ editNotice }}</span>
      <button
        type="button"
        class="channel-list__notice-close"
        aria-label="关闭提示"
        @click="editNotice = ''"
      >
        ✕
      </button>
    </p>

    <ChannelListPanel
      v-if="canReadChannel"
      :rows="visibleRows"
      :status="status"
      :error-message="errorMessage"
      @refresh="load"
      @notify="notify = $event"
      @edit="openRowEdit"
    />

    <template #band>
      <div v-for="item in bandStats" :key="item.label" class="channel-band__item">
        <span class="channel-band__label">{{ item.label }}</span>
        <span class="channel-band__value">{{ item.value }}</span>
        <span class="channel-band__hint">{{ item.hint }}</span>
      </div>
    </template>

    <!--
      提交/清空由 FormDrawer 的固定底栏驱动（`@submit` + `footer-hint`），
      子表单不再自建按钮 —— 否则全屏后会出现两组动作按钮（实测缺陷）。
    -->
    <FormDrawer
      :open="drawerOpen"
      :title="drawerTitle"
      :subtitle="drawerSubtitle"
      :submit-text="drawerMode === 'create' ? '提交建档（走审批）' : '保存'"
      :cancel-text="drawerMode === 'create' ? '取消' : '取消'"
      :submitting="formBusy"
      width="lg"
      @close="drawerOpen = false"
      @submit="submitDrawerForm"
    >
      <template #footer-hint>
        <button
          v-if="drawerMode === 'create' && createFormRef"
          type="button"
          class="button is-ghost"
          :disabled="formBusy || readonly"
          @click="createFormRef.reset()"
        >
          清空
        </button>
      </template>
      <PayPageState
        v-if="editLoading"
        state="loading"
        title="加载中"
        description="正在读取已有渠道档案，用于编码查重与编辑选择。"
      />
      <PayPageState
        v-else-if="editError"
        state="error"
        title="渠道档案加载失败"
        :description="editError"
        @retry="loadEditRows"
      />
      <ChannelCreateForm
        v-else-if="drawerMode === 'create'"
        ref="createFormRef"
        :channels="editRows"
        :readonly="readonly"
        @done="onEditDone"
      />
      <ChannelEditForm
        v-else
        ref="editFormRef"
        :channels="editRows"
        :readonly="readonly"
        :can-read="canReadChannel"
        :can-status="canStatusChannel"
        :initial-code="editInitialCode"
        @done="onEditDone"
      />
    </FormDrawer>
  </CrudPage>
</template>

<style scoped>
/* 成功提示条：与 KPI/表格同一视觉族，用主色左边条而不是整块染色 */
.channel-list__notice {
  display: flex;
  gap: var(--space-3);
  align-items: flex-start;
  justify-content: space-between;
  padding: var(--space-3) var(--space-4);
  margin-bottom: var(--space-3);
  color: var(--ink-2);
  font-size: var(--text-body-sm);
  line-height: 1.65;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-left: 3px solid var(--accent);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
}

.channel-list__notice-text {
  flex: 1;
  min-width: 0;
}

.channel-list__notice-close {
  flex: 0 0 auto;
  padding: 0 4px;
  color: var(--ink-4);
  font-family: inherit;
  font-size: var(--text-label-sm);
  background: none;
  border: 0;
  cursor: pointer;
}

.channel-list__notice-close:hover {
  color: var(--ink-1);
}

.channel-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.channel-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.channel-band__value {
  color: var(--ink-1);
  font-weight: var(--weight-semibold);
  font-size: var(--text-kpi-sm);
  font-variant-numeric: tabular-nums;
  letter-spacing: var(--tracking-tight);
}

.channel-band__hint {
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.6;
}
</style>
