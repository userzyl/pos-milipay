<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { createIdempotencyKey, describeRequestError } from '@pos-web/shared'
import { PayPageState, PayStatStrip, type PayStatItem , PayModal, } from '@pos-web/ui'
import {
  CREDENTIAL_WARN_TIERS,
  activateCredential,
  daysUntil,
  fetchCredentials,
  fetchExpiringCredentials,
  type CredentialRow
} from '@/api/credential'
import { session } from '@/stores/instance'
import CredentialTable from './credential/CredentialTable.vue'
import CredentialForm from './credential/CredentialForm.vue'

/**
 * P-OP-21 授权令牌与证书台账（需求 §4.12）。
 *
 * 三条不能省的规则：
 * 1. **只显末 4 位**：明细明文永不回传、永不回显、永不进审计；
 * 2. **30 / 15 / 7 天三档预警**：到期未换 → 该号源自动停用，不等下单失败；
 * 3. **轮换是并存不是替换**：新凭证 `PENDING_ACTIVATE`、旧凭证保持 `ACTIVE`，
 *    并存 ≥ 7 天后切流。所以「激活」是独立权限码、独立动作。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('channel.credential.list')
const canWrite = auth.can('channel.credential.write') && !readonly
const canActivate = auth.can('channel.credential.activate') && !readonly

const rows = ref<readonly CredentialRow[]>([])
const expiring = ref<readonly CredentialRow[]>([])
const loading = ref(false)
const errorMessage = ref('')
const notice = ref('')
const busy = ref(false)
const showForm = ref(false)

const filters = reactive({ channel_code: '', status: '' })

const stats = computed<readonly PayStatItem[]>(() => {
  const expired = rows.value.filter((row) => row.status === 'EXPIRED').length
  const soon = rows.value.filter((row) => {
    const days = daysUntil(row.expire_date)
    return days !== null && days >= 0 && days <= 7
  }).length
  return [
    {
      label: '凭证总数',
      value: String(rows.value.length),
      unit: '个',
      hint: '凭证作用是号源，不是渠道或用户'
    },
    {
      label: '已过期',
      value: String(expired),
      unit: '个',
      tone: expired > 0 ? ('down' as const) : ('neutral' as const),
      hint: '过期未换 → 该号源自动停用，不等下单失败'
    },
    {
      label: '7 天内到期',
      value: String(soon),
      unit: '个',
      tone: soon > 0 ? ('warn' as const) : ('neutral' as const),
      hint: '最高优先级：需排轮换窗口，双版本并存 ≥ 7 天'
    },
    {
      label: '30 天内到期',
      value: String(expiring.value.length),
      unit: '个',
      hint: `预警档位：${CREDENTIAL_WARN_TIERS.join(' / ')} 天，通知平台运营与商务`
    }
  ]
})

async function load(): Promise<void> {
  if (!canRead) return
  loading.value = true
  errorMessage.value = ''
  try {
    const [list, exp] = await Promise.all([
      fetchCredentials({
        channel_code: filters.channel_code || undefined,
        status: filters.status || undefined
      }),
      fetchExpiringCredentials().catch(() => [])
    ])
    rows.value = list
    expiring.value = exp
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    loading.value = false
  }
}

async function activate(row: CredentialRow): Promise<void> {
  if (!canActivate) return
  if (
    !window.confirm(
      `确认激活 ${row.credential_no}（${row.serial_mask}）？\n\n激活后新请求切到该凭证，旧凭证进入退役期。\n并存不足 7 天就切流，出问题时没有回退余地。`
    )
  ) {
    return
  }
  busy.value = true
  notice.value = ''
  errorMessage.value = ''
  try {
    await activateCredential(row.credential_no, createIdempotencyKey())
    notice.value = `${row.credential_no} 已激活。旧凭证进入退役期，建议保留至少 7 天再吊销。`
    await load()
  } catch (caught) {
    errorMessage.value = describeRequestError(caught)
  } finally {
    busy.value = false
  }
}

/** 表单提交成功：提示 + 收起 + 刷新。 */
async function onFormDone(message: string): Promise<void> {
  notice.value = message
  showForm.value = false
  await load()
}

function onReset(): void {
  filters.channel_code = ''
  filters.status = ''
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <section class="page page-enter">
    <header class="page__header">
      <h1 class="page__title">授权令牌与证书台账</h1>
      <p class="page__hint">
        只显末 4 位与到期日，明文永不回传、永不回显、永不进审计。到期 30 / 15 / 7 天三档预警；
        过期未换 → 该号源自动停用，不等下单失败。
      </p>
    </header>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      title="没有查看凭证台账的权限"
      description="当前账号缺少「凭证读取」权限。凭证可动用渠道资金，仅平台安全岗与渠道运维可查；如需轮换，请联系渠道运维。"
    />

    <template v-else>
      <PayStatStrip :items="stats" label="凭证概览" />

      <p v-if="notice" class="page__info" role="status">{{ notice }}</p>
      <p v-if="errorMessage" class="page__error" role="alert">{{ errorMessage }}</p>

      <div class="toolbar">
        <label class="field">
          <span>渠道</span>
          <select v-model="filters.channel_code" @change="load">
            <option value="">全部渠道</option>
            <option value="WXPAY">微信支付</option>
            <option value="ALIPAY">支付宝</option>
            <option value="UNIONPAY">银联·银行</option>
            <option value="DCEP">数字人民币</option>
          </select>
        </label>
        <label class="field">
          <span>状态</span>
          <select v-model="filters.status" @change="load">
            <option value="">全部状态</option>
            <option value="ACTIVE">生效中</option>
            <option value="EXPIRING">即将到期</option>
            <option value="EXPIRED">已过期</option>
            <option value="PENDING_ACTIVATE">待激活</option>
          </select>
        </label>
        <div class="toolbar__actions">
          <button type="button" class="button is-ghost" @click="onReset">重置</button>
          <button v-if="canWrite" type="button" class="button" @click="showForm = !showForm">
            {{ showForm ? '收起' : '新增 / 轮换凭证' }}
          </button>
        </div>
      </div>

      <PayModal
        :open="showForm && canWrite"
        title="新增 / 轮换凭证"
        width="lg"
        @close="showForm = false"
      >
        <CredentialForm
          @done="onFormDone"
          @failed="(message) => (errorMessage = message)"
          @cancel="showForm = false"
        />
      </PayModal>

      <CredentialTable
        :rows="rows"
        :loading="loading"
        :error-text="errorMessage"
        :busy="busy"
        :can-activate="canActivate"
        @retry="load"
        @activate="activate"
      />

      <p class="foot-note">
        没有「查看明文」入口，这是设计而非缺失：接口层面就不返回明文，平台按点凭证，
        服务商与商户的响应里物理不存在这些字段。
      </p>
    </template>
  </section>
</template>

<style scoped>
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: end;
  justify-content: space-between;
  margin-bottom: var(--space-3);
}

.toolbar__actions {
  display: flex;
  gap: var(--space-2);
}

.foot-note {
  margin: var(--space-3) 0 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

/* ── 玻璃拟态皮肤：优先使用 packages/ui 令牌，未生效时回退（不改 packages/ui） ── */

/* 列表逐项入场：最多 6 项，之后直接呈现，避免长列表拖慢首屏 */

/* 表单卡与步骤条同样使用玻璃面，避免页内出现两种材质 */

/* 详情抽屉：玻璃面板 + 模糊遮罩，保持与页面卡片同一材质 */

/* 筛选区焦点反馈：不改查询时机，只让当前操作位置立刻可见 */

</style>
