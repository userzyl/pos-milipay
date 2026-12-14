import { createFixtureAdapter, matchEnum, matchKeyword, pageOf } from '@pos-web/request'
import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { buildWorkbenchSnapshot } from './workbench'
import { formatBp as formatBpOf } from '../rate-rules'
import { LOG_TYPE_META } from '../log'
import {
  ALLOCATION_ROWS,
  allocationQuota,
  allocate,
  checkAllocate,
  recycle
} from './allocation'
import { queryLogDetail, queryLogs, queryTrace, verifyChain } from './log'
import {
  AGENT_PROFITS,
  MERCHANT_RATES,
  RATE_VERSIONS,
  SP_PROFITS,
  effectVersion,
  rollbackVersion,
  saveAgentChain,
  submitBatch,
  submitRate,
  trialRate
} from './rate'
import { approvalExecuteFixtureRoutes } from './approval-execute'
import { channelSourceFixtureRoutes } from './channel-source'
import { missingFixtureRoutes } from './missing'
import { dmAdminFixtureRoutes, dmRecords } from './dm-admin'
import { mchCreateFixtureRoutes } from './mch-create'
import { spOnboardFixtureRoutes } from './sp-onboard'
import { opExtFixtureRoutes } from './routes-ext'
import {
  ACCOUNTS,
  APPROVALS,
  CHANNELS,
  JOBS,
  MERCHANTS,
  ORDERS,
  RECON_DIFFS,
  RISK_RULES,
  ROLES,
  SERVICE_PROVIDERS,
  SETTLEMENTS,
  SOURCES,
  daysAgo,
  minutesAgo
} from './seed'

/**
 * op 端 fixtures 路由表（见 docs/前端交付分解与共同基准 §4）。
 *
 * 只做三件事：筛选、分页、把种子数据包成真实 DTO 形状。
 * **不做业务计算**：金额展示串已在种子层用 `formatFen` 生成；
 * 需要"计算"的地方（如状态流转）只做**状态赋值**，不推导金额。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const notFound = (message: string): FixtureResult => ({
  code: '40400001',
  message,
  httpStatus: 404
})
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

/**
 * 任务定义 fixtures 用后端 JobDefView 口径（snake_case）。
 * seed 的 JOBS 仍是旧形状（job_group/cron/shard_total/readonly_flags/last_run_*），
 * 这里做一次转换，避免把已废弃字段透给前端；/job/execute 仍用旧 seed 判定禁重跑。
 */
interface JobDefFixtureRow {
  job_code: string
  job_name: string
  category: string
  financial: boolean
  dimension: string
  cron_expr: string
  timeout_seconds: number
  retry_times: number
  retry_backoff_seconds: number
  alarm_group: string | null
  handbook_url: string | null
  owner: string | null
  status: string
  exclusive_duty: string | null
  remark: string | null
}
const jobDefRows: JobDefFixtureRow[] = JOBS.map((row) => ({
  job_code: row.job_code,
  job_name: row.job_name,
  category: row.job_group,
  financial: row.fund_related,
  dimension: 'SINGLE',
  cron_expr: row.cron,
  timeout_seconds: 600,
  retry_times: 3,
  retry_backoff_seconds: 60,
  alarm_group: null,
  handbook_url: null,
  owner: null,
  status: row.status,
  // 旧 readonly_flags 的 NO_DISABLE 即后端 exclusive_duty 的语义来源。
  exclusive_duty: row.readonly_flags.includes('NO_DISABLE') ? 'UNIQUE_FUND_DUTY' : null,
  remark: null
}))

function jobCronValid(expr: string): boolean {
  return expr.trim().split(/\s+/).length === 6
}

/** 导出提交回执：后端 ExportTaskVo 口径（camelCase），前端 normalizer 兼容。 */
let exportSeq = 0
function exportAccepted(exportType: string): FixtureResult {
  exportSeq += 1
  const now = new Date().toISOString()
  return ok({
    exportNo: `EX20261209${String(exportSeq).padStart(3, '0')}`,
    exportType,
    status: 'DONE',
    rowCnt: 1842,
    filterJson: '{}',
    createdBy: 'admin',
    createdAt: now,
    finishedAt: now
  })
}

export const opFixtureRoutes: readonly FixtureRoute[] = [
  ...channelSourceFixtureRoutes,
  ...missingFixtureRoutes,
  ...approvalExecuteFixtureRoutes,
  ...dmAdminFixtureRoutes,
  ...mchCreateFixtureRoutes,
  ...spOnboardFixtureRoutes,
  ...opExtFixtureRoutes,
  // ------------------------------------------------------------ 会话
  {
    method: 'GET',
    path: '/v1/account/me',
    handler: () =>
      ok({
        account: { id: 'U0001', name: '平台管理员' },
        tenant: '0',
        roles: ['ADMIN'],
        // fixtures 下放全量权限码，便于逐页验收；真实环境以服务端下发为准。
        permissions: ALL_OP_PERMISSIONS,
        data_scope: 'PLATFORM',
        entry: 'MGMT',
        readonly: false,
        pwd_must_change: false
      })
  },

  {
    method: 'POST',
    path: '/v1/auth/login',
    handler: (request) => {
      const body = request.body as
        | { tenant_code?: string; account?: string; password?: string }
        | null
      if (!body?.tenant_code || !body.account || !body.password) {
        return rejected('租户编码、账号、密码必填')
      }
      return ok({
        account_id: 'U0001',
        tenant_id: '0',
        tenant_code: body.tenant_code,
        entry: 'MGMT',
        roles: ['ADMIN'],
        permissions: ALL_OP_PERMISSIONS,
        data_scope: 'PLATFORM',
        readonly: false,
        pwd_must_change: false
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/auth/refresh',
    handler: () =>
      ok({
        account_id: 'U0001',
        tenant_id: '0',
        tenant_code: 'PLATFORM',
        entry: 'MGMT',
        roles: ['ADMIN'],
        permissions: ALL_OP_PERMISSIONS,
        data_scope: 'PLATFORM',
        readonly: false,
        pwd_must_change: false
      })
  },
  {
    method: 'POST',
    path: '/v1/auth/logout',
    handler: () => ok(null)
  },

  // ------------------------------------------------------------ 工作台
  {
    method: 'GET',
    path: '/v1/admin/workbench',
    // 聚合在 handler 侧完成：页面拿到的是可直接渲染的结论，不做任何求和/比例换算。
    handler: () => ok(buildWorkbenchSnapshot())
  },

  // ------------------------------------------------------------ 渠道
  {
    method: 'GET',
    path: '/v1/admin/channel/list',
    handler: (request) => {
      const rows = CHANNELS.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.channel_name, row.channel_code) &&
          matchEnum(request.query.get('status'), row.status)
      )
      return ok(rows)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/channel/detail',
    handler: (request) => {
      const code = request.query.get('channel_code')
      const found = CHANNELS.find((row) => row.channel_code === code)
      return found ? ok(found) : notFound('渠道不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/channel/status',
    handler: (request) => {
      const body = request.body as { channel_code?: string; status?: string } | null
      if (!body?.channel_code || !body.status) return rejected('渠道编码与状态必填')
      const found = CHANNELS.find((row) => row.channel_code === body.channel_code)
      if (!found) return notFound('渠道不存在')
      // 需求 §4.10.1：有在途交易时下线被拒。
      if (body.status === 'DISABLED' && found.online_source_count > 0) {
        return rejected(`尚有 ${found.online_source_count} 个在线号源，请先摘路由并停用号源`)
      }
      return ok({ ...found, status: body.status })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/channel/create',
    handler: (request) => {
      const body = request.body as { channel_code?: string; channel_name?: string } | null
      if (!body?.channel_code || !body.channel_name) return rejected('渠道编码与名称必填')
      if (CHANNELS.some((row) => row.channel_code === body.channel_code)) {
        return rejected(`渠道编码 ${body.channel_code} 已存在`)
      }
      return ok({ ...CHANNELS[0], channel_code: body.channel_code, channel_name: body.channel_name })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/channel/update',
    handler: (request) => {
      const body = request.body as
        | { channel_code?: string; channel_type?: string; channel_name?: string }
        | null
      if (!body?.channel_code) return rejected('渠道编码必填')
      const found = CHANNELS.find((row) => row.channel_code === body.channel_code)
      if (!found) return notFound('渠道不存在')
      // 需求 §4.10.1：渠道类型创建后不可改。
      if (body.channel_type && body.channel_type !== found.channel_type) {
        return rejected('渠道类型创建后不可修改，请新建渠道并迁移号源')
      }
      return ok({ ...found, channel_name: body.channel_name ?? found.channel_name })
    }
  },

  // ------------------------------------------------------------ 号源
  {
    method: 'GET',
    path: '/v1/admin/source/list',
    handler: (request) => {
      const rows = SOURCES.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.source_no, row.source_name) &&
          matchEnum(request.query.get('status'), row.status) &&
          matchEnum(request.query.get('channel_code'), row.channel_code) &&
          matchEnum(request.query.get('sp_no'), row.sp_no)
      )
      // 需求 §4.10.3：默认异常优先（未取态降序 → 状态 → 创建时间）。这里按未知态降序。
      const sorted = [...rows].sort((a, b) => b.unknown_count - a.unknown_count)
      return ok(sorted)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/source/detail',
    handler: (request) => {
      const no = request.query.get('source_no')
      const found = SOURCES.find((row) => row.source_no === no)
      return found ? ok(found) : notFound('号源不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/source/status',
    handler: (request) => {
      const body = request.body as { source_no?: string; status?: string } | null
      if (!body?.source_no || !body.status) return rejected('号源编号与状态必填')
      const found = SOURCES.find((row) => row.source_no === body.source_no)
      if (!found) return notFound('号源不存在')
      // 需求 §4.10.2：下线后不可再启用，只能新建。
      if (found.status === 'OFFLINE' && body.status !== 'OFFLINE') {
        return rejected('已下线号源不可再启用，请新建号源')
      }
      return ok({ ...found, status: body.status })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/source/create',
    handler: (request) => {
      const body = request.body as
        | {
            sp_no?: string
            channel_code?: string
            source_name?: string
            region_tag?: string
          }
        | null
      if (!body?.sp_no || !body.channel_code || !body.source_name) {
        return rejected('归属服务商、渠道、号源名称必填')
      }
      // 需求 §4.10.1：适配器未实现的渠道禁止新建号源。
      const channel = CHANNELS.find((row) => row.channel_code === body.channel_code)
      if (channel && !channel.adapter_ready) {
        return rejected(`渠道 ${channel.channel_name} 适配器未实现，不能新建号源`)
      }

      // ---- §3.7 硬约束⑦：号源必须同时有渠道与服务商，不允许"无主号源"。
      const ownerSp = body.sp_no
      if (!ownerSp || ownerSp === '0' || ownerSp === 'NONE') {
        return rejected('号源必须同时有渠道与服务商，不允许无主号源（§3.7 ⑦）')
      }

      // ---- §3.7 硬约束②：号源唯一 = 服务商 + 渠道 + 区域标签。
      // 缺了这条，同一服务商在同一渠道的同一区域可以建出两个号源，
      // 交易会被随机分到其中一个，事后再也无法按区域对平。
      const regionTag = (body.region_tag ?? '').trim()
      if (!regionTag) {
        return rejected(
          '区域标签必填：号源唯一性按「服务商 + 渠道 + 区域标签」判定（§3.7 ②）。不同区域的收单主体与税务归属可能不同，必须分开建号源'
        )
      }
      const duplicated = SOURCES.some(
        (row) =>
          row.sp_no === ownerSp &&
          row.channel_code === body.channel_code &&
          row.region_tag === regionTag
      )
      if (duplicated) {
        return rejected(
          `号源重复：服务商 ${ownerSp} 在渠道 ${body.channel_code} 的区域「${regionTag}」已有号源（§3.7 ② 号源唯一）`
        )
      }

      return ok({
        ...SOURCES[0],
        source_no: 'A-NEW',
        source_name: body.source_name,
        sp_no: ownerSp,
        channel_code: body.channel_code,
        region_tag: regionTag
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/source/migrate',
    handler: (request) => {
      const body = request.body as { source_no?: string; target_sp_no?: string } | null
      if (!body?.source_no || !body.target_sp_no) return rejected('号源与目标服务商必填')
      const found = SOURCES.find((row) => row.source_no === body.source_no)
      if (!found) return notFound('号源不存在')
      // 需求 §4.8：迁移前需确认在途与商户绑定。
      if (found.unknown_count > 0) {
        return rejected(`存在 ${found.unknown_count} 笔未知态交易，请先收敛后再迁移`)
      }
      return ok({ ...found, sp_no: body.target_sp_no })
    }
  },

  // ------------------------------------------------------------ 费率与分润（§5.7）
  {
    method: 'GET',
    path: '/v1/admin/rate/list',
    // 一个接口四种 scope：VERSION / MERCHANT / SP_PROFIT / AGENT_PROFIT。
    // scope 显式必填——不给默认值，"取错范围"不能变成静默错误。
    handler: (request) => {
      const scope = request.query.get('scope') ?? ''
      const keyword = request.query.get('keyword')
      const spNo = request.query.get('sp_no')

      if (scope === 'MERCHANT') {
        return ok(
          MERCHANT_RATES.filter(
            (row) => matchKeyword(keyword, row.mch_name, row.mch_no) && matchEnum(spNo, row.sp_no)
          )
        )
      }
      if (scope === 'SP_PROFIT') {
        return ok(SP_PROFITS.filter((row) => matchKeyword(keyword, row.sp_name, row.sp_no)))
      }
      if (scope === 'AGENT_PROFIT') {
        return ok(AGENT_PROFITS.filter((row) => matchEnum(spNo, row.sp_no)))
      }
      if (scope === 'VERSION') {
        return ok(
          RATE_VERSIONS.filter(
            (row) =>
              matchEnum(request.query.get('target_type'), row.target_type) &&
              matchEnum(request.query.get('status'), row.status) &&
              matchKeyword(keyword, row.target_name, row.target_no, row.version_no)
          )
        )
      }
      return rejected('scope 必填：MERCHANT / SP_PROFIT / AGENT_PROFIT / VERSION')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/rate/trial',
    // 试算不落库、不产生版本；校验复用 rate-rules 的同一套函数。
    handler: (request) => {
      const body = request.body as
        | { target_type?: string; target_no?: string; target_rate_bp?: number }
        | null
      if (!body?.target_no || body.target_rate_bp === undefined) {
        return rejected('目标对象与目标费率必填')
      }
      return ok(
        trialRate({
          target_type: body.target_type ?? 'MERCHANT',
          target_no: body.target_no,
          target_rate_bp: Number(body.target_rate_bp)
        })
      )
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/rate/save',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体必填')

      // 代理分润保存走同一个 save 接口，靠 scope 分流。
      if (body['scope'] === 'AGENT_PROFIT') {
        const spNo = body['sp_no'] as string | undefined
        const rules = body['rules'] as
          | readonly { agent_no: string; profit_bp: number }[]
          | undefined
        if (!spNo) return rejected('服务商编号必填')
        if (!rules) return rejected('分润规则必填')
        const result = saveAgentChain({ sp_no: spNo, rules })
        if (!result.ok) {
          return rejected(
            `分润链校验未通过：${result.violations.join('；')}` +
              `（已分配 ${formatBpOf(result.allocated_bp)}，剩余可分配 ${formatBpOf(result.remain_bp)}）`
          )
        }
        return ok(result)
      }

      const targetNo = body['target_no'] as string | undefined
      const targetRateBp = body['target_rate_bp']
      const basisNo = body['basis_no'] as string | undefined
      if (!targetNo || targetRateBp === undefined) return rejected('目标对象与目标费率必填')
      if (!Number.isInteger(Number(targetRateBp))) {
        return rejected('费率必须是万分比整数（bp），不接受小数')
      }
      if (!basisNo) return rejected('商户费率调价必须填写费率确认书编号')

      const urgent = body['urgent'] === true
      const urgentReason = body['urgent_reason'] as string | undefined
      if (urgent && (!urgentReason || urgentReason.trim().length < 4)) {
        return rejected('紧急调价必须填写至少 4 个字的原因，并完成双人确认')
      }

      // 同一对象已有待生效/审批中版本时不允许再提交（两个待生效版本不允许并存）。
      const pending = RATE_VERSIONS.find(
        (row) =>
          row.target_no === targetNo &&
          (row.status === 'PENDING_EFFECT' || row.status === 'APPROVING')
      )
      if (pending) {
        return rejected(
          `存在在途版本 ${pending.version_no}（${pending.status === 'APPROVING' ? '审批中' : '待生效'}），` +
            '请先撤回或等生效后再调价；两个待生效版本不允许并存'
        )
      }

      const existing = MERCHANT_RATES.find((row) => row.mch_no === targetNo)
      if (existing && Number(targetRateBp) < existing.min_cost_bp) {
        return rejected(
          `低于号源最低成本 ${formatBpOf(existing.min_cost_bp)}，平台会亏钱，请联系平台商务`
        )
      }
      if (existing && Number(targetRateBp) > existing.self_max_bp) {
        return rejected(`高于合同约定最高费率 ${formatBpOf(existing.self_max_bp)}，请走平台审批`)
      }

      return ok(
        submitRate({
          target_type: (body['target_type'] as string) ?? 'MERCHANT',
          target_no: targetNo,
          target_rate_bp: Number(targetRateBp),
          basis_no: basisNo,
          effective_time: (body['effective_time'] as string) ?? 'NEXT_DAY',
          urgent,
          urgent_reason: urgentReason
        })
      )
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/rate/effect',
    handler: (request) => {
      const body = request.body as { version_no?: string } | null
      if (!body?.version_no) return rejected('版本号必填')
      const found = RATE_VERSIONS.find((row) => row.version_no === body.version_no)
      // 审批通过只代表允许执行；未到"待生效"的不能直接生效（§5.7.3 第 3/4 步）。
      if (found && found.status !== 'PENDING_EFFECT') {
        return rejected(
          `当前状态 ${found.status} 不允许直接生效；必须先经审批通过（待生效）才能执行`
        )
      }
      return ok(effectVersion(body.version_no))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/rate/rollback',
    handler: (request) => {
      const body = request.body as { version_no?: string; reason?: string } | null
      if (!body?.version_no) return rejected('版本号必填')
      if (!body.reason || body.reason.trim().length < 2) return rejected('回滚原因至少 2 个字')
      // 回滚不是删除新版本，而是生成一个把值改回旧值的新版本（§5.7.6）。
      return ok(rollbackVersion(body.version_no))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/rate/batch',
    handler: (request) => {
      const body = request.body as
        | { scope?: string; scope_value?: string; target_rate_bp?: number; basis_no?: string }
        | null
      if (!body?.scope || !body.scope_value) return rejected('批量范围与范围值必填')
      if (body.target_rate_bp === undefined) return rejected('目标费率必填')
      if (!body.basis_no) return rejected('批量调价必须填写费率确认书编号')
      const result = submitBatch({
        scope: body.scope,
        scope_value: body.scope_value,
        target_rate_bp: Number(body.target_rate_bp)
      })
      // 部分对象校验失败时整单拒绝，不做"成功一部分"（§5.7.6）。
      if (result.rejected.length > 0) {
        return rejected(
          `批量调价整单拒绝：${result.total} 个对象中 ${result.rejected.length} 个校验失败，` +
            `其余 ${result.total - result.rejected.length} 个也不生效。首个失败：` +
            `${result.rejected[0]?.mch_no} ${result.rejected[0]?.reason}`
        )
      }
      return ok(result)
    }
  },

  // ------------------------------------------------------------ 号源分配（§4.10.4）
  // 后端 SourceAllocationAdminController 真实端点；分配是授权关系，不是字段拷贝。
  {
    method: 'GET',
    path: '/v1/admin/source/allocations',
    handler: (request) => {
      const sourceNo = request.query.get('source_no')
      if (!sourceNo) return rejected('号源编号必填')
      return ok(ALLOCATION_ROWS.filter((row) => row.source_no === sourceNo))
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/source/allocations/by-merchant',
    handler: (request) => {
      const tenantId = request.query.get('tenant_id')
      if (!tenantId) return rejected('租户编号必填')
      const mchNo = request.query.get('mch_no')
      // fixture-only：平台会话 tenant 为 '0'，真实后端按租户精确过滤会返回空；
      // 本地演示放开跨租户，仅用于让页面可用，不代表生产语义。
      const rows = tenantId === '0'
        ? [...ALLOCATION_ROWS]
        : ALLOCATION_ROWS.filter((row) => row.tenant_id === tenantId)
      return ok(rows.filter((row) => matchEnum(mchNo, row.mch_no)))
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/source/allocation/quota',
    handler: (request) => {
      const sourceNo = request.query.get('source_no')
      if (!sourceNo) return rejected('号源编号必填')
      return ok(allocationQuota(sourceNo))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/source/allocation/grant',
    handler: (request) => {
      const body = request.body as {
        source_no?: string
        mch_no?: string
        tenant_id?: string
        scene?: string | null
        requested_fen?: number
      } | null
      if (!body?.source_no || !body.mch_no || !body.tenant_id) {
        return rejected('号源、商户与租户编号必填')
      }
      if (!Number.isSafeInteger(Number(body.requested_fen)) || Number(body.requested_fen) <= 0) {
        return rejected('本次申请额度必须是大于 0 的整数分')
      }
      // 三道闸统一由 checkAllocate 判定，失败不改动任何状态。
      const check = checkAllocate({
        source_no: body.source_no,
        mch_no: body.mch_no,
        quota_fen: Number(body.requested_fen)
      })
      if (!check.ok) return rejected(check.reason)
      return ok(allocate({
        source_no: body.source_no,
        mch_no: body.mch_no,
        tenant_id: body.tenant_id,
        scene: body.scene ?? null,
        requested_fen: Number(body.requested_fen)
      }))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/source/allocation/revoke',
    handler: (request) => {
      const body = request.body as {
        source_no?: string
        mch_no?: string
        scene?: string | null
        reason?: string
      } | null
      if (!body?.reason || body.reason.trim() === '') return rejected('回收原因必填（审计要求）')
      const result = recycle({
        source_no: body.source_no ?? '',
        mch_no: body.mch_no ?? '',
        scene: body.scene ?? null,
        reason: body.reason
      })
      // 有在途 / 未结退款时拒绝，blocked_reason 原文含笔数与金额，界面原样展示。
      if (!result.ok) return rejected(result.blocked_reason ?? '回收被拒绝')
      return ok(result.data)
    }
  },

  // ------------------------------------------------------------ 服务商
  {
    method: 'GET',
    path: '/v1/admin/sp',
    handler: (request) => {
      const rows = SERVICE_PROVIDERS.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.sp_name, row.sp_no) &&
          matchEnum(request.query.get('status'), row.status)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/sp/detail',
    handler: (request) => {
      const no = request.query.get('sp_no')
      const found = SERVICE_PROVIDERS.find((row) => row.sp_no === no)
      return found ? ok(found) : notFound('服务商不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/sp/review',
    handler: (request) => {
      const body = request.body as { no?: string; status?: string } | null
      if (!body?.no || !body.status) return rejected('服务商号与目标状态必填')
      const found = SERVICE_PROVIDERS.find((row) => row.sp_no === body.no)
      if (!found) return notFound('服务商不存在')
      return ok({ ...found, status: body.status })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/sp/create',
    handler: (request) => {
      const body = request.body as
        | { sp_name?: string; credit_code?: string; create_mode?: string }
        | null
      if (!body?.sp_name || !body.credit_code) return rejected('名称与统一社会信用代码必填')
      // 需求 §5.6.1：信用代码全局查重。
      if (SERVICE_PROVIDERS.some((row) => row.credit_code === body.credit_code)) {
        return rejected('该统一社会信用代码已存在主体，请勿重复新建')
      }
      return ok({
        ...SERVICE_PROVIDERS[0],
        sp_no: 'SP20269999',
        sp_name: body.sp_name,
        status: body.create_mode === 'SELF_TRIAL' ? 'TRIAL' : 'ACTIVE'
      })
    }
  },

  // ------------------------------------------------------------ 商户
  {
    method: 'GET',
    path: '/v1/admin/mch/list',
    handler: (request) => {
      const rows = MERCHANTS.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.mch_name, row.mch_no) &&
          matchEnum(request.query.get('status'), row.status) &&
          matchEnum(request.query.get('sp_no'), row.sp_no)
      )
      return ok(rows)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/mch/detail',
    handler: (request) => {
      const no = request.query.get('mch_no')
      const found = MERCHANTS.find((row) => row.mch_no === no)
      return found ? ok(found) : notFound('商户不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/mch/review',
    handler: (request) => {
      const body = request.body as { no?: string; status?: string } | null
      if (!body?.no || !body.status) return rejected('商户号与目标状态必填')
      const found = MERCHANTS.find((row) => row.mch_no === body.no)
      if (!found) return notFound('商户不存在')
      return ok({ ...found, status: body.status })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/mch/applyments',
    handler: (request) => {
      const rows = MERCHANTS.filter((row) => row.apply_no !== null)
        .filter((row) => matchEnum(request.query.get('status'), row.apply_status ?? null))
        .map((row) => ({
          apply_no: row.apply_no,
          tenant_id: row.tenant_id,
          mch_no: row.mch_no,
          mch_name: row.mch_name,
          sp_no: row.sp_no,
          entry_mode: row.entry_mode,
          step: row.apply_step,
          status: row.apply_status,
          platform_explain: row.apply_status === 'PENDING' ? '待渠道场景回执' : null
        }))
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/mch/apply/advance',
    handler: (request) => {
      const body = request.body as { apply_no?: string; target_step?: string } | null
      if (!body?.apply_no || !body.target_step) return rejected('申请单号与目标步骤必填')
      return ok({
        apply_no: body.apply_no,
        step: body.target_step,
        status: 'PENDING',
        platform_explain: null
      })
    }
  },

  // ------------------------------------------------------------ 直连商户
  // 列表/详情读 `dm-admin.ts` 的可变状态：写操作改的是同一份，避免"建档成功但列表看不到"。
  {
    method: 'GET',
    path: '/v1/admin/dm',
    handler: (request) => {
      const rows = dmRecords().filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.mch_name, row.mch_no) &&
          matchEnum(request.query.get('status'), row.status)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/dm/detail',
    handler: (request) => {
      const no = request.query.get('mch_no')
      const found = dmRecords().find((row) => row.mch_no === no)
      return found ? ok(found) : notFound('直连商户不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/dm/export',
    handler: (request) => {
      const status = request.query.get('status') ?? 'ALL'
      return ok({
        export_no: `EX20261208DM${status.slice(0, 4).padEnd(4, '0')}`,
        status: 'RUNNING',
        row_cnt: null,
        export_type: '直连商户'
      })
    }
  },

  // ------------------------------------------------------------ 交易
  {
    method: 'GET',
    path: '/v1/admin/trade/orders',
    handler: (request) => {
      const rows = ORDERS.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.pay_no, row.out_trade_no) &&
          matchEnum(request.query.get('status'), row.status) &&
          matchEnum(request.query.get('channel_code'), row.channel_code) &&
          matchEnum(request.query.get('tenant_id'), row.tenant_id)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/trade/orders/detail',
    handler: (request) => {
      const no = request.query.get('pay_no')
      const found = ORDERS.find((row) => row.pay_no === no)
      return found ? ok(found) : notFound('交易不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/trade/orders/close',
    handler: (request) => {
      const body = request.body as { pay_no?: string } | null
      if (!body?.pay_no) return rejected('支付单号必填')
      const found = ORDERS.find((row) => row.pay_no === body.pay_no)
      if (!found) return notFound('交易不存在')
      if (found.status === 'SUCCESS') return rejected('已支付成功的订单不能关闭')
      return ok({ ...found, status: 'CLOSED' })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/trade/abnormals',
    handler: (request) => {
      const rows = ORDERS.filter((row) => row.status === 'UNKNOWN' || row.status === 'PROCESSING').map(
        (row, index) => ({
          id: index + 1,
          pay_no: row.pay_no,
          tenant_id: row.tenant_id,
          pool_type: row.status === 'UNKNOWN' ? 'UNKNOWN' : 'PROCESSING',
          first_seen_at: row.created_at,
          deadline_at: row.created_at,
          query_count: 3 + index,
          last_query_at: row.created_at,
          status: 'PENDING',
          handler: null,
          resolution: null,
          reason_code: null,
          closed_at: null
        })
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/trade/abnormal/close',
    handler: (request) => {
      const body = request.body as { pay_no?: string; resolution?: string } | null
      if (!body?.pay_no || !body.resolution) return rejected('支付单号与处置结论必填')
      return ok({ pay_no: body.pay_no, status: 'RESOLVED' })
    }
  },

  // ------------------------------------------------------------ 结算与财务
  {
    method: 'GET',
    path: '/v1/admin/settle/orders',
    handler: (request) => {
      const rows = SETTLEMENTS.filter(
        (row) =>
          matchEnum(request.query.get('status'), row.status) &&
          matchEnum(request.query.get('tenant_id'), row.tenant_id)
      )
      return ok(rows)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/settle/orders/detail',
    handler: (request) => {
      const no = request.query.get('settle_no')
      const found = SETTLEMENTS.find((row) => row.settle_no === no)
      return found ? ok(found) : notFound('结算单不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/settle/orders/confirm',
    handler: (request) => {
      const body = request.body as { settle_no?: string } | null
      if (!body?.settle_no) return rejected('结算单号必填')
      const found = SETTLEMENTS.find((row) => row.settle_no === body.settle_no)
      if (!found) return notFound('结算单不存在')
      // 需求 §10.3：仅 CALCULATED 可确认。
      if (found.status !== 'CALCULATED') {
        return rejected(`当前状态 ${found.status} 不允许确认，仅 CALCULATED 可确认`)
      }
      return ok({ ...found, status: 'CONFIRMED', confirmed_by: 'admin' })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/recon/batches',
    handler: () =>
      ok([
        /*
         * 字段名对齐 `ReconBatchView`（api/settle.ts:58）：
         * platform_cnt / matched_cnt / diff_cnt。
         * 原实现用 platform_rows / diff_count，前端读不到 → 三个数字列全显示 —，
         * 对账批次看起来"没有数据"，运营以为没跑对账。
         */
        {
          batch_no: 'RC20261207001',
          channel_code: 'WXPAY',
          settle_date: '2026-12-07',
          round_no: 1,
          file_cnt: 1842,
          platform_cnt: 1840,
          matched_cnt: 1838,
          diff_cnt: 2,
          platform_amount: 2864100,
          channel_amount: 2864300,
          platform_only_cnt: 1,
          channel_only_cnt: 1,
          status: 'DIFF_PENDING'
        },
        {
          batch_no: 'RC20261206001',
          channel_code: 'ALIPAY',
          settle_date: '2026-12-06',
          round_no: 1,
          file_cnt: 902,
          platform_cnt: 902,
          matched_cnt: 902,
          diff_cnt: 0,
          platform_amount: 1120400,
          channel_amount: 1120400,
          platform_only_cnt: 0,
          channel_only_cnt: 0,
          status: 'MATCHED'
        }
      ])
  },
  {
    method: 'GET',
    path: '/v1/admin/recon/diffs',
    handler: (request) => {
      const rows = RECON_DIFFS.filter(
        (row) =>
          matchEnum(request.query.get('status'), row.status) &&
          matchEnum(request.query.get('diff_type'), row.diff_type)
      )
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/recon/diffs/handle',
    handler: (request) => {
      /*
       * 前端 `ReconDiffHandleDraft`（api/settle.ts:208）发的是 `reason_code`（原因码），
       * 不是自由文本 `reason`。原实现只读 `reason`，于是每次提交都报
       * "处置原因至少 2 个字"——按钮永远点不动。
       * 两个字段都收：reason_code 是必填分类码，reason 是可选补充说明。
       */
      const body = request.body as
        | { diff_no?: string; action?: string; reason_code?: string; reason?: string }
        | null
      if (!body?.diff_no || !body.action) return rejected('差异编号与处置动作必填')
      if (!body.reason_code && !body.reason) {
        return rejected('必须选择处置原因码：差异处置要能归类统计')
      }
      if (body.reason_code && body.reason_code.trim().length < 2) {
        return rejected('处置原因码不合法')
      }
      const found = RECON_DIFFS.find((row) => row.diff_no === body.diff_no)
      if (!found) return notFound('差异不存在')
      if (found.status === 'RESOLVED') return rejected('该差异已销账，不能重复处置')
      return ok({ ...found, status: 'RESOLVED', action: body.action, handler: 'admin' })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/settle/invoices',
    handler: () => ok([])
  },
  {
    method: 'GET',
    path: '/v1/admin/settle/balances',
    handler: () =>
      /*
       * 字段名必须与 `AccountBalance`（api/settle.ts:303）一致。
       * 原来用的是 balance_fen/frozen_fen/in_transit_fen，
       * 前端读 balance/available/frozen/in_transit → 全部 undefined，
       * 页面把资金显示成 0。**看不见钱的余额页比没有余额页更危险。**
       *
       * 金额口径：余额由流水推导（§10.1）：balance = available + frozen + in_transit。
       */
      ok([
        {
          account_no: 'ACC-M202600001-CNY',
          tenant_id: 't200',
          account_type: 'MERCHANT',
          currency: 'CNY',
          balance: 1864200,
          available: 1827400,
          frozen: 12800,
          in_transit: 24000,
          last_flow_no: 'FL20261209001',
          last_check_at: '2026-12-09T06:00:00+08:00'
        },
        {
          account_no: 'ACC-PLATFORM-CNY',
          tenant_id: null,
          account_type: 'PLATFORM',
          currency: 'CNY',
          balance: 968400,
          available: 968400,
          frozen: 0,
          in_transit: 0,
          last_flow_no: 'FL20261209002',
          last_check_at: '2026-12-09T06:00:00+08:00'
        }
      ])
  },
  {
    method: 'GET',
    path: '/v1/admin/settle/payouts',
    handler: () => ok([])
  },
  {
    method: 'GET',
    path: '/v1/admin/settle/profits',
    handler: () =>
      ok([
        {
          profit_no: 'PF202612001',
          sp_no: 'SP20260001',
          tenant_id: 't100',
          period: '2026-12-01~2026-12-07',
          profit_fen: 128600,
          profit_display: '1,286.00',
          status: 'CONFIRMED',
          settle_no: 'ST20261207001'
        },
        {
          profit_no: 'PF202612002',
          sp_no: 'SP20260002',
          tenant_id: 't101',
          period: '2026-12-01~2026-12-07',
          profit_fen: 32400,
          profit_display: '324.00',
          status: 'PENDING',
          settle_no: null
        }
      ])
  },

  // ------------------------------------------------------------ 风控
  {
    method: 'GET',
    path: '/v1/admin/risk/rules',
    handler: (request) => {
      const rows = RISK_RULES.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.rule_name, row.rule_no) &&
          matchEnum(request.query.get('status'), row.status)
      )
      return ok(rows)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/risk/rules/detail',
    handler: (request) => {
      const no = request.query.get('rule_no')
      const found = RISK_RULES.find((row) => row.rule_no === no)
      return found ? ok(found) : notFound('规则不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/risk/rule',
    handler: (request) => {
      const body = request.body as { rule_no?: string; rule_name?: string; threshold?: string } | null
      if (!body?.rule_no || !body.rule_name) return rejected('规则编号与名称必填')
      if (!body.threshold) return rejected('阈值表达式必填')
      const found = RISK_RULES.find((row) => row.rule_no === body.rule_no)
      return ok(
        found
          ? { ...found, rule_name: body.rule_name, threshold: body.threshold, version_no: found.version_no + 1 }
          : { ...RISK_RULES[0], rule_no: body.rule_no, rule_name: body.rule_name, threshold: body.threshold }
      )
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/risk/lists',
    handler: () => ok([])
  },
  {
    method: 'GET',
    path: '/v1/admin/risk/inspection',
    handler: () => ok([])
  },
  {
    method: 'GET',
    path: '/v1/admin/risk/judicial',
    handler: () => ok([])
  },
  {
    method: 'GET',
    // 前端 `fetchRiskEvidences`（api/risk.ts:213）请求的是复数 `/risk/evidences`。
    // 原来 fixture 挂的是单数 `/risk/evidence` → 取证包列表永久空白 + 重试按钮常驻。
    path: '/v1/admin/risk/evidences',
    handler: () =>
      ok([
        {
          package_no: 'EV20261201001',
          hold_no: 'LH20261201001',
          tenant_id: 't200',
          scope: 'MERCHANT:M202600001',
          row_cnt: 1826,
          file_ref: 'oss://evidence/EV20261201001.zip',
          // 文件哈希是唯一可复核的完整性凭据（§12.5）。
          file_hash: 'sha256:9f2c8a1d4b7e6c3a5f8d2b9e1c4a7f6d3e8b5c2a9f1d6e3b8c5a2f9d6e3b1c8a',
          generated_by: 'ops.wang',
          approved_by: 'admin',
          purpose: '涉诉财产保全取证',
          generated_at: '2026-12-01T11:20:00+08:00'
        }
      ])
  },

  // ------------------------------------------------------------ 路由
  {
    method: 'GET',
    path: '/v1/admin/route/rules',
    handler: () =>
      ok([
        {
          rule_no: 'RT-001',
          rule_name: '餐饮场景默认路由',
          status: 'ENABLED',
          version_no: 3,
          hit_count: 18420,
          priority: 10,
          scope: 'CATEGORY:5812',
          weight_source: '号源权重表'
        },
        {
          rule_no: 'RT-002',
          rule_name: '大额交易走银联',
          status: 'ENABLED',
          version_no: 1,
          hit_count: 210,
          priority: 20,
          scope: 'AMOUNT>=500000',
          weight_source: '号源权重表'
        },
        {
          rule_no: 'RT-003',
          rule_name: '测试规则（已停用）',
          status: 'DISABLED',
          version_no: 1,
          hit_count: 0,
          priority: 99,
          scope: 'ALL',
          weight_source: '号源权重表'
        }
      ])
  },
  {
    method: 'GET',
    path: '/v1/admin/route/weights',
    handler: () =>
      ok(
        SOURCES.map((row) => ({
          source_no: row.source_no,
          source_name: row.source_name,
          channel_code: row.channel_code,
          weight: row.source_no === 'A-001' ? 80 : row.source_no === 'A-002' ? 40 : 60,
          status: row.status
        }))
      )
  },
  {
    method: 'GET',
    path: '/v1/admin/route/degrades',
    handler: () =>
      ok([
        {
          degrade_no: 'DG-001',
          scope: 'SOURCE',
          target: 'A-002',
          reason: '失败率 4.2% 超阈值 3%',
          level: 'L1',
          status: 'ACTIVE',
          started_at: daysAgo(1)
        }
      ])
  },
  {
    method: 'GET',
    path: '/v1/admin/route/decisions',
    handler: () => ok([])
  },

  // ------------------------------------------------------------ 开放
  {
    method: 'GET',
    path: '/v1/admin/open/apps',
    handler: () =>
      // 前端用 getPage 取，必须回分页结构；返回裸数组会抛 ENVELOPE 错误。
      ok({ list: [
        {
          app_id: 'app_m202600001',
          app_name: '张三火锅-收银小程序',
          mch_no: 'M202600001',
          status: 'ENABLED',
          webhook_status: 'HEALTHY',
          secret_tail: '8f2c',
          ip_whitelist: '203.0.113.10',
          created_at: daysAgo(400),
          quota_qps: 50,
          quota_daily: 100000
        },
        {
          app_id: 'app_m202600003',
          app_name: '王五便利店-自助收银',
          mch_no: 'M202600003',
          status: 'DISABLED',
          webhook_status: 'BACKLOG',
          secret_tail: '1a9d',
          ip_whitelist: '',
          created_at: daysAgo(30),
          quota_qps: 20,
          quota_daily: 20000
        }
      ], total: 3, page: 1, page_size: 20, has_more: false })
  },
  {
    method: 'GET',
    path: '/v1/admin/open/apps/detail',
    handler: (request) => {
      const id = request.query.get('app_id')
      return ok({
        app_id: id,
        app_name: '张三火锅-收银小程序',
        status: 'ENABLED',
        secret_tail: '8f2c',
        webhook_url: 'https://example.com/pay/notify',
        ip_whitelist: '203.0.113.10',
        quota_qps: 50,
        quota_daily: 100000,
        rotate_due_at: minutesAgo(-3 * 1440)
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/open/apps/status',
    handler: (request) => {
      const body = request.body as { app_id?: string; status?: string } | null
      if (!body?.app_id || !body.status) return rejected('应用 ID 与状态必填')
      return ok({ app_id: body.app_id, status: body.status })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/open/apps/rotate',
    handler: (request) => {
      const body = request.body as { app_id?: string } | null
      if (!body?.app_id) return rejected('应用 ID 必填')
      return ok({
        app_id: body.app_id,
        app_secret: 'sk_fixture_once_only_9f8e7d6c5b4a3210',
        secret_tail: '3210',
        notice: '该密钥只显示一次，关闭后不可再查'
      })
    }
  },

  // ------------------------------------------------------------ SaaS
  {
    method: 'GET',
    path: '/v1/admin/govern/plans',
    handler: () =>
      ok([
        {
          plan_no: 'PL-STD',
          plan_name: '标准版',
          tier: 'STANDARD',
          status: 'ACTIVE',
          price_fen: 2990000,
          price_display: '29,900.00',
          quota_mch: 500,
          quota_source: 20,
          quota_qps: 200
        },
        {
          plan_no: 'PL-PRO',
          plan_name: '专业版',
          tier: 'PRO',
          status: 'ACTIVE',
          price_fen: 8990000,
          price_display: '89,900.00',
          quota_mch: 3000,
          quota_source: 100,
          quota_qps: 1000
        },
        {
          plan_no: 'PL-TRIAL',
          plan_name: '试用版',
          tier: 'TRIAL',
          status: 'ACTIVE',
          price_fen: 0,
          price_display: '0.00',
          quota_mch: 20,
          quota_source: 3,
          quota_qps: 20
        }
      ])
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/tenants',
    handler: (request) => {
      const rows = [
        {
          tenant_id: 't100',
          tenant_name: 'A 公司（餐饮支付服务）',
          tenant_type: 'SERVICE_PROVIDER',
          status: 'ACTIVE',
          plan_name: '标准版',
          expire_date: '2027-06-30',
          arrears_days: 0,
          degrade_level: 'L0',
          plan_no: 'PLAN_STD',
          trial_end_at: null,
          activated_at: '2026-01-15'
        },
        {
          tenant_id: 't101',
          tenant_name: 'B 公司（本地生活）',
          tenant_type: 'SERVICE_PROVIDER',
          status: 'TRIAL',
          plan_name: '试用版',
          expire_date: '2026-12-18',
          arrears_days: 0,
          degrade_level: 'L0',
          plan_no: 'PLAN_TRIAL',
          trial_end_at: '2026-12-18',
          activated_at: null
        },
        {
          tenant_id: 't200',
          tenant_name: '张三火锅店',
          tenant_type: 'MERCHANT',
          status: 'ACTIVE',
          plan_name: '标准版',
          expire_date: '2027-03-31',
          arrears_days: 0,
          degrade_level: 'L0',
          plan_no: 'PLAN_STD',
          trial_end_at: null,
          activated_at: '2026-01-15'
        },
        {
          tenant_id: 't202',
          tenant_name: '王五便利店',
          tenant_type: 'MERCHANT',
          status: 'ACTIVE',
          plan_name: '标准版',
          expire_date: '2026-12-05',
          arrears_days: 3,
          degrade_level: 'L1',
          plan_no: 'PLAN_STD',
          trial_end_at: null,
          activated_at: '2026-01-15'
        },
        {
          tenant_id: 't203',
          tenant_name: '某物业公司',
          tenant_type: 'MERCHANT',
          status: 'FROZEN',
          plan_name: '标准版',
          expire_date: '2026-11-20',
          arrears_days: 18,
          degrade_level: 'L4',
          plan_no: 'PLAN_STD',
          trial_end_at: null,
          activated_at: null
        },
      ].filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.tenant_name, row.tenant_id) &&
          matchEnum(request.query.get('status'), row.status)
      )
      /*
       * 前端用 `getPage` 取（api/saas.ts:82），必须回分页结构。
       * 原来回裸数组，页面每次打开都报"分页响应结构不正确"并停在加载失败，
       * 租户列表根本看不到——同类问题在开放应用页也出现过一次。
       */
      return ok({ list: rows, total: rows.length, page: 1, page_size: 20, has_more: false })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/tenants/degrade',
    handler: (request) => {
      const body = request.body as { tenant_id?: string; level?: string; reason?: string } | null
      if (!body?.tenant_id || !body.level) return rejected('租户与目标等级必填')
      if (!body.reason || body.reason.trim().length < 2) return rejected('停机原因至少 2 个字')
      // 需求 §14.3：L4 也必须保留四项能力位。
      return ok({
        tenant_id: body.tenant_id,
        degrade_level: body.level,
        preserved: ['REFUND', 'RECON', 'QUERY', 'SETTLE']
      })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/saas/bills',
    handler: () => ok([])
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/saas/renewals',
    handler: () =>
      ok([
        {
          tenant_id: 't101',
          tenant_name: 'B 公司（本地生活）',
          expire_date: '2026-12-18',
          stage: 'D30',
          risk_flag: 'HIGH',
          result: null
        },
        {
          tenant_id: 't202',
          tenant_name: '王五便利店',
          expire_date: '2026-12-05',
          stage: 'OVERDUE',
          risk_flag: 'CRITICAL',
          result: 'CHURNING'
        }
      ])
  },

  // ------------------------------------------------------------ 治理
  {
    method: 'GET',
    path: '/v1/admin/govern/accounts',
    handler: (request) => {
      const rows = ACCOUNTS.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.loginName, row.displayName) &&
          matchEnum(request.query.get('status'), row.status) &&
          matchEnum(request.query.get('tenant_id'), row.tenantId)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/roles',
    handler: (request) => {
      const rows = ROLES.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.roleName, row.roleCode) &&
          matchEnum(request.query.get('tenant_id'), row.tenantId)
      )
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/accounts/create',
    handler: (request) => {
      const body = request.body as
        | { login_name?: string; display_name?: string; role_codes?: readonly string[] }
        | null
      if (!body?.login_name || !body.display_name) return rejected('登录名与姓名必填')
      if (!body.role_codes || body.role_codes.length === 0) return rejected('至少选择一个角色')
      if (ACCOUNTS.some((row) => row.loginName === body.login_name)) {
        return rejected(`登录名 ${body.login_name} 已存在`)
      }
      return ok({ ...ACCOUNTS[0], userNo: 'U9999', loginName: body.login_name })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/accounts/status',
    handler: (request) => {
      const body = request.body as { user_no?: string; status?: string } | null
      if (!body?.user_no || !body.status) return rejected('账号与目标状态必填')
      // 需求 §3.11：不能停用自己。
      if (body.user_no === 'U0001' && body.status === 'DISABLED') {
        return rejected('不能停用当前登录账号')
      }
      return ok({ user_no: body.user_no, status: body.status })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/accounts/reset',
    handler: (request) => {
      const body = request.body as { user_no?: string } | null
      if (!body?.user_no) return rejected('账号必填')
      return ok({ user_no: body.user_no, temp_password: 'Tmp@2026#reset', must_change: true })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/approvals',
    handler: (request) => {
      const rows = APPROVALS.filter((row) => matchEnum(request.query.get('status'), row.status))
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/approvals/decide',
    handler: (request) => {
      const body = request.body as { approval_no?: string; decision?: string; comment?: string } | null
      if (!body?.approval_no || !body.decision) return rejected('审批单号与结论必填')
      // 需求 §15.1：审批通过 ≠ 执行。
      return ok({
        approval_no: body.approval_no,
        status: body.decision === 'APPROVE' ? 'APPROVED_PENDING_EXEC' : 'REJECTED',
        executed: false
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/approvals/execute',
    handler: (request) => {
      const body = request.body as { approval_no?: string } | null
      if (!body?.approval_no) return rejected('审批单号必填')
      const found = APPROVALS.find((row) => row.approval_no === body.approval_no)
      if (!found) return notFound('审批单不存在')
      if (found.status !== 'APPROVED_PENDING_EXEC') {
        return rejected('仅「已通过待执行」的审批单可执行')
      }
      return ok({ approval_no: body.approval_no, status: 'EXECUTED', executed: true })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/configs',
    handler: () => ok([])
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/tickets',
    handler: () => ok([])
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/announcements',
    handler: () => ok([])
  },
  {
    method: 'GET',
    path: '/v1/admin/job/definitions',
    handler: (request) => {
      const rows = jobDefRows.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.job_name, row.job_code) &&
          matchEnum(request.query.get('status'), row.status)
      )
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/job/definition/create',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体必填')
      const code = String(body.job_code ?? '')
      const name = String(body.job_name ?? '')
      const cron = String(body.cron_expr ?? '')
      const handbook = String(body.handbook_url ?? '')
      if (!code || !name || !cron) return rejected('任务编码、名称与 cron 必填')
      if (!jobCronValid(cron)) return rejected('cron 必须为 6 位（秒 分 时 日 月 周）')
      if (!handbook) return rejected('处置手册必填')
      if (jobDefRows.some((row) => row.job_code === code)) {
        return rejected(`任务编码 ${code} 已存在`)
      }
      const financial = body.financial === true
      const submitter = String(body.submitter ?? 'admin')
      const confirmer = String(body.confirmer ?? '')
      if (financial && (!confirmer || confirmer === submitter)) {
        return rejected('资金类任务需双人：确认人必填且不得与提交人相同')
      }
      const created: JobDefFixtureRow = {
        job_code: code,
        job_name: name,
        category: String(body.category ?? 'TRADE'),
        financial,
        dimension: String(body.dimension ?? 'SINGLE'),
        cron_expr: cron,
        timeout_seconds: Number(body.timeout_seconds ?? 600),
        retry_times: Number(body.retry_times ?? 3),
        retry_backoff_seconds: Number(body.retry_backoff_seconds ?? 60),
        alarm_group: body.alarm_group ? String(body.alarm_group) : null,
        handbook_url: handbook,
        owner: body.owner ? String(body.owner) : null,
        status: 'DISABLED',
        exclusive_duty: body.exclusive_duty ? String(body.exclusive_duty) : null,
        remark: body.remark ? String(body.remark) : null
      }
      jobDefRows.push(created)
      return ok(created)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/job/definition/edit',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const code = String(body?.job_code ?? '')
      const found = jobDefRows.find((row) => row.job_code === code)
      if (!found) return notFound('任务不存在')
      const cron = String(body?.cron_expr ?? found.cron_expr)
      if (!jobCronValid(cron)) return rejected('cron 必须为 6 位（秒 分 时 日 月 周）')
      const opNo = String(body?.op_no ?? '')
      if (found.financial && cron !== found.cron_expr && opNo.trim().length < 4) {
        return rejected('资金类任务改 cron 必须填写审批单号（至少 4 字）')
      }
      const next: JobDefFixtureRow = {
        ...found,
        cron_expr: cron,
        timeout_seconds: Number(body?.timeout_seconds ?? found.timeout_seconds),
        retry_times: Number(body?.retry_times ?? found.retry_times),
        retry_backoff_seconds: Number(body?.retry_backoff_seconds ?? found.retry_backoff_seconds),
        alarm_group: body?.alarm_group ? String(body.alarm_group) : found.alarm_group,
        owner: body?.owner ? String(body.owner) : found.owner,
        remark: body?.remark ? String(body.remark) : found.remark
      }
      jobDefRows[jobDefRows.indexOf(found)] = next
      return ok(next)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/job/definition/disable',
    handler: (request) => {
      const code = request.query.get('job_code')
      if (!code) return rejected('job_code 必填')
      const found = jobDefRows.find((row) => row.job_code === code)
      if (!found) return notFound('任务不存在')
      if (found.exclusive_duty) {
        return rejected(`「${found.job_name}」是资金类唯一职责任务，禁止停用`)
      }
      const next = { ...found, status: 'DISABLED' }
      jobDefRows[jobDefRows.indexOf(found)] = next
      return ok(next)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/job/definition/enable',
    handler: (request) => {
      const code = request.query.get('job_code')
      if (!code) return rejected('job_code 必填')
      const found = jobDefRows.find((row) => row.job_code === code)
      if (!found) return notFound('任务不存在')
      if (found.financial) {
        const confirmer = request.query.get('confirmer') ?? ''
        if (!confirmer) return rejected('资金类任务启用需双人确认')
      }
      const next = { ...found, status: 'ENABLED' }
      jobDefRows[jobDefRows.indexOf(found)] = next
      return ok(next)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/job/definition/copy',
    handler: (request) => {
      const source = request.query.get('source_job_code')
      const target = request.query.get('new_job_code')
      if (!source || !target) return rejected('source_job_code 与 new_job_code 必填')
      const found = jobDefRows.find((row) => row.job_code === source)
      if (!found) return notFound('源任务不存在')
      if (jobDefRows.some((row) => row.job_code === target)) {
        return rejected(`任务编码 ${target} 已存在`)
      }
      const created: JobDefFixtureRow = {
        ...found,
        job_code: target,
        job_name: request.query.get('new_job_name') ?? `${found.job_name}（副本）`,
        status: 'DISABLED'
      }
      jobDefRows.push(created)
      return ok(created)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/job/execute',
    handler: (request) => {
      const body = request.body as { job_code?: string; shard_no?: number | null } | null
      if (!body?.job_code) return rejected('任务编码必填')
      const found = JOBS.find((row) => row.job_code === body.job_code)
      if (!found) return notFound('任务不存在')
      // 需求 §15.4.3：归档类禁重跑。
      if (found.readonly_flags.includes('NO_RERUN')) {
        return rejected(`「${found.job_name}」为归档类任务，禁止重跑`)
      }
      // 后端真实返回 JobRecordVo（SNAKE_CASE），不是旧的 {accepted,record_no} 假形状。
      const now = new Date().toISOString()
      return ok({
        job_no: `JR${body.job_code}${String(body.shard_no ?? 0).padStart(3, '0')}`,
        job_code: body.job_code,
        shard_no: body.shard_no ?? null,
        status: 'RUNNING',
        started_at: now,
        finished_at: null,
        cost_ms: null,
        total_cnt: null,
        fail_cnt: null,
        trace_id: 'tr-exec-demo'
      })
    }
  },
  // 日志中心（§15.6）：后端 Controller 路径。
  // 顺序敏感：categories 必须排在 {category} 通配之前，否则单段通配会先吃掉它。
  {
    method: 'GET',
    path: '/v1/admin/logs/categories',
    handler: () => ok(LOG_TYPE_META.map((m) => m.code))
  },
  {
    method: 'GET',
    path: '/v1/admin/logs/{category}',
    handler: (request) => ok(queryLogs(request))
  },
  {
    method: 'GET',
    path: '/v1/admin/logs/{category}/detail',
    handler: (request) => {
      const id = request.query.get('id') ?? ''
      const found = id ? queryLogDetail(id) : null
      return found ? ok(found) : notFound('日志不存在')
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/logs/trace/{traceId}',
    handler: (request) => {
      const traceId = request.pathParams.traceId
      return traceId ? ok(queryTrace(traceId)) : rejected('traceId 必填')
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/logs/chain/verify',
    handler: (request) => {
      const tenantId = request.query.get('tenant_id')
      return tenantId ? ok(verifyChain(request.query)) : rejected('tenant_id 必填')
    }
  },
  // 统一导出中心（§3.12.3）：后端 ExportAdminController 的 10 个按域端点。
  // 响应用后端 ExportTaskVo 真实 camelCase 形状；page 用固定序号区分任务号。
  {
    method: 'POST',
    path: '/v1/admin/trade/orders/export',
    handler: () => exportAccepted('TRADE')
  },
  {
    method: 'POST',
    path: '/v1/admin/settle/orders/export',
    handler: () => exportAccepted('SETTLE')
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/tenants/export',
    handler: () => exportAccepted('TENANTS')
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/saas/bills/export',
    handler: () => exportAccepted('BILLS')
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/saas/renewals/export',
    handler: () => exportAccepted('RENEWALS')
  },
  {
    method: 'POST',
    path: '/v1/admin/channel/export',
    handler: () => exportAccepted('CHANNELS')
  },
  {
    method: 'POST',
    path: '/v1/admin/source/export',
    handler: () => exportAccepted('SOURCES')
  },
  {
    method: 'POST',
    path: '/v1/admin/sp/export',
    handler: () => exportAccepted('SERVICE_PROVIDERS')
  },
  {
    method: 'POST',
    path: '/v1/admin/mch/export',
    handler: () => exportAccepted('MERCHANTS')
  },
  {
    method: 'GET',
    path: '/v1/admin/export/{export_no}',
    handler: (request) => ({
      data: {
        export_no: request.pathParams['export_no'],
        // 后端 ExportTaskPO 实际落 PENDING/RUNNING/DONE/FAILED，无 SUCCESS 状态
        status: 'DONE',
        row_cnt: 1842,
        file_hash: 'sha256:9f2a1c',
        expire_at: minutesAgo(-7 * 1440),
        download_count: 0,
        watermark: '导出人 admin · 导出时间 2026-12-08 17:30 · 任务号 ' + request.pathParams['export_no']
      }
    })
  },
  {
    method: 'GET',
    path: '/v1/admin/export/{export_no}/download',
    handler: () => ({ data: 'fixture-export-placeholder' })
  }
]

/**
 * fixtures 下的全量 op 权限码。
 *
 * 目的：让每个页面都能被打开验收；真实环境由 `/v1/account/me` 下发，
 * 前端仍按 `can()` 做减法，不存在"fixtures 放行即等于线上放行"。
 */
export const ALL_OP_PERMISSIONS: readonly string[] = [
  /*
   * 审计发现：这里有 5 个码漏登记，导致对应页签/按钮被 `can()` 过滤掉、
   * 永不渲染——表现是"功能做了但看不见"，比报错更难排查。
   * 清单与 PERMISSION_CODES 对齐，新增权限码时两处都要加。
   */
  'channel.scene.read',
  'channel.scene.write',
  'risk.hold.read',
  'risk.hold.write',
  'channel.channel.export',
  'channel.source.export',
  'trade.order.export',
  'channel.channel.read',
  'channel.channel.detail',
  'channel.channel.status',
  'channel.capability.read',
  'channel.capability.write',
  'channel.category.read',
  'channel.category.write',
  'channel.statusmap.read',
  'channel.config.write',
  'channel.maintenance.read',
  'channel.maintenance.write',
  'channel.source.read',
  'channel.source.detail',
  'channel.account.online',
  'channel.capacity.read',
  'channel.capacity.write',
  'channel.capacity.reserve',
  'channel.cost.read',
  'channel.cost.write',
  'channel.health.read',
  'channel.appid.read',
  'channel.appid.write',
  'sp.profile.read',
  'sp.profile.detail',
  'sp.profile.review',
  // 服务商开通（需求 §5.1 A 商务开通 / P-OP-02b）：写路径的唯一入口权限。
  'sp.profile.create',
  'merchant.profile.read',
  'merchant.profile.detail',
  'merchant.profile.review',
  'merchant.profile.create',
  'merchant.apply.review',
  'merchant.applyment.read',
  'merchant.direct.read',
  'merchant.direct.detail',
  'merchant.direct.export',
  'merchant.direct.status',
  'merchant.direct.create',
  'merchant.direct.update',
  'merchant.direct.resign',
  'merchant.direct.combinedisable',
  'merchant.direct.close',
  // 直连商户写操作（需求 §7.1；前端先约定，后端待补登记）
  'dm.mch.create',
  'dm.mch.update',
  'dm.mch.settle',
  'dm.mch.deactivate',
  'dm.mch.close',
  'trade.order.page',
  'trade.order.detail',
  'trade.order.close',
  'trade.abnormal.read',
  'trade.abnormal.write',
  'trade.refund.read',
  'trade.dispute.read',
  'finance.settlement.read',
  'finance.settlement.detail',
  'finance.settlement.confirm',
  'finance.settlement.balanceread',
  'finance.settlement.flowread',
  'finance.settlement.write',
  'finance.payout.read',
  'finance.payout.create',
  'finance.payout.review',
  'finance.recon.read',
  'finance.recon.diffread',
  'finance.recon.write',
  'finance.invoice.read',
  'finance.invoice.write',
  'finance.adjust.create',
  'finance.deposit.read',
  'finance.deposit.write',
  'finance.deposit.review',
  'finance.split.create',
  'finance.profit.read',
  'finance.profit.detail',
  'finance.profit.bill',
  'finance.profit.write',
  'route.rule.read',
  'route.rule.detail',
  'route.rule.write',
  'route.rule.status',
  'route.decision.read',
  'route.weight.read',
  'route.weight.write',
  'route.degrade.read',
  'route.degrade.write',
  'route.recover.write',
  'risk.rule.read',
  'risk.rule.detail',
  'risk.rule.update',
  'risk.list.read',
  'risk.inspection.read',
  'risk.judicial.read',
  'risk.evidence.read',
  'risk.disposition.read',
  'open.app.read',
  'open.app.detail',
  'open.app.status',
  'open.secret.rotate',
  'open.webhook.write',
  'open.quota.write',
  'saas.plan.read',
  'saas.plan.detail',
  'saas.plan.write',
  'saas.tenant.page',
  'saas.tenant.detail',
  'saas.tenant.close',
  'saas.bill.page',
  'saas.bill.detail',
  'saas.bill.paid',
  'saas.renewal.page',
  'saas.renewal.detail',
  'gov.account.read',
  'gov.account.write',
  // 账号 CRUD（需求 §3.11 / F-14）：五个动作各一个码，接真时由后端 OpenAPI 提供。
  'gov.account.create',
  'gov.account.edit',
  'gov.account.disable',
  'gov.account.resetpwd',
  'gov.account.handover',
  'gov.role.read',
  'gov.role.write',
  'gov.approval.read',
  'gov.approval.write',
  'gov.approval.execute',
  'gov.config.read',
  'gov.config.write',
  'gov.job.read',
  'gov.job.write',
  'gov.job.execute',
  'gov.log.read',
  'gov.log.export',
  'gov.ticket.read',
  'gov.announcement.read',
  'export.center.read',
  'export.center.create',
  // 费率与分润（§5.7 / AUD-14）
  'rate.version.read',
  'rate.version.detail',
  'rate.version.save',
  'rate.version.trial',
  'rate.version.approval',
  'rate.version.effect',
  'rate.version.rollback',
  'rate.version.batch',
  'rate.version.selfadjust',
  'profit.rule.read',
  'profit.rule.write',
  // 日志中心（§15.6 / AUD-16）
  'gov.audit.log.search',
  'gov.audit.log.detail',
  'gov.audit.log.trace',
  'gov.audit.log.categories',
  'gov.audit.log.chainverify',
  // 证书与凭证台账（§4.12 / AUD-02）
  'channel.credential.list',
  'channel.credential.write',
  'channel.credential.activate',
  'channel.credential.expiring',
  // 渠道新建与编辑（§4.10.1 / P-OP-17）
  'channel.channel.create',
  // 号源新建与迁移换绑（§4.10.2 / P-OP-18）
  'channel.source.create',
  // 接口配置与联调清单（§4.13.7 / P-OP-22）
  'channel.param.read',
  'channel.param.write',
  // 统一导出中心（§3.12.3 / P-OP-24）
  'export.task.read',
  'export.task.create',
  'export.task.download',
  // 商户资质台账（§6.12 / P-OP-25）
  'merchant.kyc.read',
  'merchant.kyc.submit',
  'merchant.kyc.approve',
  'merchant.kyc.reject',
  // 停用作业链（§5.5、§6.13.2 / P-OP-26）
  'merchant.deactivate.list',
  'merchant.deactivate.detail',
  'merchant.deactivate.items',
  'merchant.deactivate.advance',
  'merchant.deactivate.approve',
  // 任务定义管理（§15.4 / P-OP-28）
  'job.definition.read',
  'job.definition.get',
  'job.definition.create',
  'job.definition.edit',
  'job.definition.disable',
  'job.definition.enable',
  'job.definition.copy'
  // 收银台 4 权限码已移除：P-CS-01..05 为用户明确「不做」（报告 §2.6），
  // fixtures 不再放行这四个码，避免页面收敛后仍残留假权限。
]

export { createFixtureAdapter }
