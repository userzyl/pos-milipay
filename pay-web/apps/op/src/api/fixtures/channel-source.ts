import type { FixtureResult, FixtureRoute } from '@pos-web/request'

/**
 * 渠道与号源配置面板的 fixtures（审计发现 10 个接口零 fixture）。
 *
 * 这一组对应 §4.2 / §4.3 / §4.7 / §4.8 / §8.1 的日常配置面。
 * 之前这 10 个接口在前端都有调用、页面也都画好了，但 fixtures 里
 * 一个都没有——表现是**每打开一个页签就是 404 或空**，
 * 运营没法做任何渠道/号源配置。
 *
 * 数据都做成可变记录（`Map`），保证"保存后能看到"，
 * 否则验收时无法区分"前端没刷新"和"后端没落库"。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

// ---------------------------------------------------------------- 渠道能力矩阵

interface CapabilityRow {
  id: number
  channel_code: string
  scene_code: string
  supported: number
  limit_tier: string | null
  settle_mode: string | null
  version: string | null
  effective_from: string | null
}

/** 九种支付场景（§4.7 场景清单）。 */
const SCENES = [
  { code: 'NATIVE', label: '扫码-主扫' },
  { code: 'JSAPI', label: '公众号/小程序' },
  { code: 'APP', label: 'APP 支付' },
  { code: 'H5', label: '手机网页' },
  { code: 'BARCODE', label: '付款码-被扫' },
  { code: 'MINIPROGRAM', label: '小程序' },
  { code: 'FACE', label: '刷脸' },
  { code: 'COMBINE', label: '合单支付' },
  { code: 'SPLIT', label: '分账' }
]

const CAPABILITIES = new Map<string, CapabilityRow[]>()
let capId = 1

function seedCapabilities(channelCode: string): CapabilityRow[] {
  // 微信支持全部九种；支付宝不支持刷脸；银联不支持小程序与合单。
  const unsupported: Record<string, string[]> = {
    ALIPAY: ['FACE'],
    UNIONPAY: ['MINIPROGRAM', 'COMBINE'],
    DCEP: ['FACE', 'COMBINE', 'SPLIT']
  }
  const blocked = unsupported[channelCode] ?? []
  return SCENES.map((scene) => ({
    id: capId++,
    channel_code: channelCode,
    scene_code: scene.code,
    supported: blocked.includes(scene.code) ? 0 : 1,
    limit_tier: scene.code === 'COMBINE' ? '需单独审批' : '标准',
    settle_mode: scene.code === 'SPLIT' ? '需协议明确' : null,
    version: 'V1',
    effective_from: '2026-01-01'
  }))
}

function capabilitiesOf(channelCode: string): CapabilityRow[] {
  if (!CAPABILITIES.has(channelCode)) {
    CAPABILITIES.set(channelCode, seedCapabilities(channelCode))
  }
  return CAPABILITIES.get(channelCode)!
}

// ---------------------------------------------------------------- 行业类目

interface CategoryRow {
  id: number
  category_code: string
  category_name: string
  mcc: string | null
  parent_code: string | null
  rate_floor: number | null
  rate_cap: number | null
  limit_daily: number | null
  forbidden: number
  status: string
}

const CATEGORIES: CategoryRow[] = [
  {
    id: 1,
    category_code: 'RESTAURANT',
    category_name: '餐饮服务',
    mcc: '5812',
    parent_code: 'LIFE',
    rate_floor: 20,
    rate_cap: 60,
    limit_daily: 5000000,
    forbidden: 0,
    status: 'ENABLED'
  },
  {
    id: 2,
    category_code: 'RETAIL',
    category_name: '零售百货',
    mcc: '5311',
    parent_code: 'LIFE',
    rate_floor: 20,
    rate_cap: 60,
    limit_daily: 5000000,
    forbidden: 0,
    status: 'ENABLED'
  },
  {
    id: 3,
    category_code: 'PREPAID',
    category_name: '预付卡',
    mcc: '6540',
    parent_code: 'RISK',
    rate_floor: 60,
    rate_cap: 100,
    limit_daily: 100000,
    forbidden: 0,
    status: 'ENABLED'
  },
  {
    id: 4,
    category_code: 'GAMBLING',
    category_name: '赌博与博彩',
    mcc: '7995',
    parent_code: 'BANNED',
    rate_floor: null,
    rate_cap: null,
    limit_daily: null,
    forbidden: 1,
    status: 'DISABLED'
  }
]

// ---------------------------------------------------------------- 状态码映射

const STATUS_MAPS = new Map<string, StatusMapRow[]>()
interface StatusMapRow {
  id: number
  channel_code: string
  raw_code: string
  platform_status: string
  retryable: number
  mapped_version: string | null
  reason: string | null
  effective_from: string | null
}

let mapId = 1
function statusMapOf(channelCode: string): StatusMapRow[] {
  if (!STATUS_MAPS.has(channelCode)) {
    STATUS_MAPS.set(channelCode, [
      {
        id: mapId++,
        channel_code: channelCode,
        raw_code: 'SUCCESS',
        platform_status: 'SUCCESS',
        retryable: 0,
        mapped_version: 'V1',
        reason: '渠道明确成功',
        effective_from: '2026-01-01'
      },
      {
        id: mapId++,
        channel_code: channelCode,
        raw_code: 'NOTPAY',
        platform_status: 'FAILED',
        retryable: 0,
        mapped_version: 'V1',
        reason: '用户未支付',
        effective_from: '2026-01-01'
      },
      {
        id: mapId++,
        channel_code: channelCode,
        raw_code: 'SYSTEMERROR',
        platform_status: 'UNKNOWN',
        retryable: 1,
        mapped_version: 'V1',
        reason: '渠道系统异常，结果未知，必须查单确认',
        effective_from: '2026-01-01'
      },
      {
        id: mapId++,
        channel_code: channelCode,
        raw_code: 'ORDERPAID',
        platform_status: 'SUCCESS',
        retryable: 0,
        mapped_version: 'V1',
        reason: '订单已支付（重复支付场景）',
        effective_from: '2026-01-01'
      }
    ])
  }
  return STATUS_MAPS.get(channelCode)!
}

// ---------------------------------------------------------------- 维护窗口

const WINDOWS = new Map<string, WindowRow[]>()
interface WindowRow {
  id: number
  channel_code: string
  window_start: string
  window_end: string
  scope_json: string | null
  reason: string | null
  status: string
}

let winId = 1
function windowsOf(channelCode: string): WindowRow[] {
  if (!WINDOWS.has(channelCode)) {
    WINDOWS.set(channelCode, [
      {
        id: winId++,
        channel_code: channelCode,
        window_start: '2026-12-12T02:00:00+08:00',
        window_end: '2026-12-12T04:00:00+08:00',
        scope_json: '{"scenes":["NATIVE","JSAPI"]}',
        reason: '渠道侧例行维护',
        status: 'PLANNED'
      }
    ])
  }
  return WINDOWS.get(channelCode)!
}

// ---------------------------------------------------------------- 号源容量

const CAPACITY = new Map<string, Record<string, unknown>>()
function capacityOf(sourceNo: string): Record<string, unknown> {
  if (!CAPACITY.has(sourceNo)) {
    CAPACITY.set(sourceNo, {
      source_no: sourceNo,
      single_limit: 500000,
      daily_limit: 50000000,
      monthly_limit: 500000000,
      tps_limit: 20,
      warn_threshold: 80,
      temp_limit: null,
      temp_expire_at: null,
      used_today: 12800000,
      used_month: 268000000
    })
  }
  return CAPACITY.get(sourceNo)!
}

// ---------------------------------------------------------------- 号源场景

const SCENES_BY_SOURCE = new Map<string, Record<string, unknown>[]>()
function scenesOf(sourceNo: string): Record<string, unknown>[] {
  if (!SCENES_BY_SOURCE.has(sourceNo)) {
    // 三态演示：已开通 / 待回执 / 未申请（§4.3）。
    SCENES_BY_SOURCE.set(sourceNo, [
      {
        source_no: sourceNo,
        scene_code: 'NATIVE',
        opened: 1,
        receipt_no: 'RC20260101001',
        opened_at: '2026-01-05',
        expire_at: '2027-01-05'
      },
      {
        source_no: sourceNo,
        scene_code: 'JSAPI',
        opened: 1,
        receipt_no: 'RC20260101002',
        opened_at: '2026-01-05',
        expire_at: '2027-01-05'
      },
      {
        source_no: sourceNo,
        scene_code: 'H5',
        opened: 0,
        receipt_no: null,
        opened_at: null,
        expire_at: null
      }
    ])
  }
  return SCENES_BY_SOURCE.get(sourceNo)!
}

// ---------------------------------------------------------------- 号源 AppID

const APPIDS = new Map<string, Record<string, unknown>[]>()
function appidsOf(sourceNo: string): Record<string, unknown>[] {
  if (!APPIDS.has(sourceNo)) {
    APPIDS.set(sourceNo, [
      {
        source_no: sourceNo,
        sp_appid: 'wxa1b2c3d4e5f60001',
        sub_appid: 'wxa1b2c3d4e5f60002',
        bind_status: 'BOUND',
        bound_at: '2026-01-10'
      }
    ])
  }
  return APPIDS.get(sourceNo)!
}

// ---------------------------------------------------------------- 号源健康

function healthOf(sourceNo: string): Record<string, unknown>[] {
  const days = ['2026-12-09', '2026-12-08', '2026-12-07']
  return days.map((day, index) => ({
    source_no: sourceNo,
    stat_date: day,
    sample_cnt: 12800 - index * 400,
    success_rate: 99.62 - index * 0.11,
    avg_cost_ms: 480 + index * 25,
    fail_top5_json: JSON.stringify([
      { code: 'SYSTEMERROR', count: 12 - index * 3 },
      { code: 'NOTENOUGH', count: 8 },
      { code: 'BANKERROR', count: 5 }
    ]),
    unknown_ratio: 0.08 + index * 0.02,
    quota_warn: index === 0 ? 1 : 0
  }))
}

// ---------------------------------------------------------------- 成本版本

const COST_VERSIONS = new Map<string, Record<string, unknown>[]>()
function costVersionsOf(sourceNo: string): Record<string, unknown>[] {
  if (!COST_VERSIONS.has(sourceNo)) {
    COST_VERSIONS.set(sourceNo, [
      {
        source_no: sourceNo,
        channel_code: 'WXPAY',
        version_no: 'CV-2026-11-01',
        effective_from: '2026-11-01',
        items_json: JSON.stringify([
          { category: 'RESTAURANT', cost_bp: 20 },
          { category: 'RETAIL', cost_bp: 22 }
        ]),
        status: 'ACTIVE',
        approved_by: 'admin',
        // 成本对服务商永久不可见（§4.1）；此处 visible_scope 仅平台。
        visible_scope: 'PLATFORM'
      },
      {
        source_no: sourceNo,
        channel_code: 'WXPAY',
        version_no: 'CV-2026-12-01',
        effective_from: '2026-12-01',
        items_json: JSON.stringify([
          { category: 'RESTAURANT', cost_bp: 19 },
          { category: 'RETAIL', cost_bp: 21 }
        ]),
        status: 'PENDING',
        approved_by: null,
        visible_scope: 'PLATFORM'
      }
    ])
  }
  return COST_VERSIONS.get(sourceNo)!
}

export const channelSourceFixtureRoutes: readonly FixtureRoute[] = [
  // -------------------------------------------------- §4.7 渠道能力矩阵
  {
    method: 'GET',
    path: '/v1/admin/channel/capabilities',
    handler: (request) => ok(capabilitiesOf(request.query.get('channel_code') ?? 'WXPAY'))
  },
  {
    method: 'POST',
    path: '/v1/admin/channel/capability',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.channel_code || !body.scene_code) return rejected('渠道与场景必填')
      const rows = capabilitiesOf(String(body.channel_code))
      const row = rows.find((item) => item.scene_code === body.scene_code)
      if (!row) return rejected('场景不存在，请先检查场景清单')
      row.supported = Number(body.supported ?? 0)
      row.limit_tier = (body.limit_tier as string | null) ?? row.limit_tier
      return ok({ ok: true })
    }
  },

  // -------------------------------------------------- §4.2 行业类目
  {
    method: 'GET',
    path: '/v1/admin/channel/categories',
    handler: () => ok(CATEGORIES)
  },
  {
    method: 'POST',
    path: '/v1/admin/channel/category',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.category_code) return rejected('类目编码必填')
      // 费率上下限必须成对，且下限不得高于上限。
      const floor = body.rate_floor as number | null
      const cap = body.rate_cap as number | null
      if (floor !== null && cap !== null && floor > cap) {
        return rejected('费率下限不得高于上限')
      }
      const row = CATEGORIES.find((item) => item.category_code === body.category_code)
      if (row) {
        if (body.rate_floor !== undefined) row.rate_floor = floor
        if (body.rate_cap !== undefined) row.rate_cap = cap
        if (body.status !== undefined) row.status = String(body.status)
      }
      return ok({ ok: true })
    }
  },

  // -------------------------------------------------- §4.2 状态码映射
  {
    method: 'GET',
    path: '/v1/admin/channel/status-map',
    handler: (request) => ok(statusMapOf(request.query.get('channel_code') ?? 'WXPAY'))
  },
  {
    method: 'POST',
    path: '/v1/admin/channel/status-map',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.channel_code || !body.raw_code) return rejected('渠道与渠道原始码必填')
      if (!body.platform_status) return rejected('平台状态必填：未映射的码会落到未知态')
      // 未知态必须可重试——不可重试的未知态等于把钱卡住不再查。
      if (body.platform_status === 'UNKNOWN' && Number(body.retryable) !== 1) {
        return rejected('未知态必须标记可重试：否则这笔交易不会再被查单，钱会永久卡住')
      }
      const rows = statusMapOf(String(body.channel_code))
      const row = rows.find((item) => item.raw_code === body.raw_code)
      if (row) {
        row.platform_status = String(body.platform_status)
        row.retryable = Number(body.retryable ?? 0)
        row.reason = (body.reason as string | null) ?? row.reason
      } else {
        rows.push({
          id: mapId++,
          channel_code: String(body.channel_code),
          raw_code: String(body.raw_code),
          platform_status: String(body.platform_status),
          retryable: Number(body.retryable ?? 0),
          mapped_version: 'V1',
          reason: (body.reason as string | null) ?? null,
          effective_from: '2026-12-09'
        })
      }
      return ok({ ok: true })
    }
  },

  // -------------------------------------------------- §4.2 维护窗口
  {
    method: 'GET',
    path: '/v1/admin/channel/maintain-window',
    handler: (request) => ok(windowsOf(request.query.get('channel_code') ?? 'WXPAY'))
  },
  {
    method: 'POST',
    path: '/v1/admin/channel/maintain-window',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.channel_code) return rejected('渠道必填')
      if (!body.window_start || !body.window_end) return rejected('窗口起止时间必填')
      const start = new Date(String(body.window_start)).getTime()
      const end = new Date(String(body.window_end)).getTime()
      if (Number.isNaN(start) || Number.isNaN(end)) return rejected('窗口时间格式不正确')
      if (end <= start) return rejected('窗口结束时间必须晚于开始时间')
      windowsOf(String(body.channel_code)).push({
        id: winId++,
        channel_code: String(body.channel_code),
        window_start: String(body.window_start),
        window_end: String(body.window_end),
        scope_json: (body.scope_json as string | null) ?? null,
        reason: (body.reason as string | null) ?? null,
        status: 'PLANNED'
      })
      return ok({ ok: true })
    }
  },

  // -------------------------------------------------- §4.3 号源容量
  {
    method: 'GET',
    path: '/v1/admin/source/capacity',
    handler: (request) => ok(capacityOf(request.query.get('source_no') ?? 'A-001'))
  },
  {
    method: 'POST',
    path: '/v1/admin/source/capacity',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.source_no) return rejected('号源必填')
      const row = capacityOf(String(body.source_no))
      // 限额三层取严（§4.6）：单笔 ≤ 日 ≤ 月，顺序不能乱。
      const single = Number(body.single_limit ?? row['single_limit'])
      const daily = Number(body.daily_limit ?? row['daily_limit'])
      const monthly = Number(body.monthly_limit ?? row['monthly_limit'])
      if (single > daily) {
        return rejected('单笔限额不得高于日限额：三层取严，越靠内层越严')
      }
      if (daily > monthly) {
        return rejected('日限额不得高于月限额：三层取严，越靠内层越严')
      }
      row['single_limit'] = single
      row['daily_limit'] = daily
      row['monthly_limit'] = monthly
      if (body.tps_limit !== undefined) row['tps_limit'] = Number(body.tps_limit)
      return ok(row)
    }
  },

  // -------------------------------------------------- §4.3 号源场景
  {
    method: 'GET',
    path: '/v1/admin/source/scenes',
    handler: (request) => ok(scenesOf(request.query.get('source_no') ?? 'A-001'))
  },
  {
    method: 'POST',
    path: '/v1/admin/source/scene',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.source_no || !body.scene_code) return rejected('号源与场景必填')
      const rows = scenesOf(String(body.source_no))
      const row = rows.find((item) => item.scene_code === body.scene_code)
      const opened = Number(body.opened ?? 0)
      // 开通必须带回执号——没有回执等于渠道没认，开了也不能进路由。
      if (opened === 1 && !body.receipt_no) {
        return rejected('开通场景必须填渠道回执号：没有回执的场景不能进路由候选')
      }
      if (row) {
        row['opened'] = opened
        row['receipt_no'] = (body.receipt_no as string | null) ?? null
        row['opened_at'] = opened === 1 ? '2026-12-09' : null
      } else {
        rows.push({
          source_no: String(body.source_no),
          scene_code: String(body.scene_code),
          opened,
          receipt_no: (body.receipt_no as string | null) ?? null,
          opened_at: opened === 1 ? '2026-12-09' : null,
          expire_at: (body.expire_at as string | null) ?? null
        })
      }
      return ok({ ok: true })
    }
  },

  // -------------------------------------------------- §4.3 号源 AppID
  {
    method: 'GET',
    path: '/v1/admin/source/appids',
    handler: (request) => ok(appidsOf(request.query.get('source_no') ?? 'A-001'))
  },
  {
    method: 'POST',
    path: '/v1/admin/source/appid',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.source_no) return rejected('号源必填')
      if (!body.sp_appid) return rejected('服务商 AppID 必填')
      const rows = appidsOf(String(body.source_no))
      rows[0] = {
        ...rows[0],
        source_no: String(body.source_no),
        sp_appid: String(body.sp_appid),
        sub_appid: (body.sub_appid as string | null) ?? null,
        bind_status: 'BOUND',
        bound_at: '2026-12-09'
      }
      return ok({ ok: true })
    }
  },

  // -------------------------------------------------- §4.3 号源健康
  {
    method: 'GET',
    path: '/v1/admin/source/health',
    handler: (request) => ok(healthOf(request.query.get('source_no') ?? 'A-001'))
  },

  // -------------------------------------------------- §4.12 成本版本
  {
    method: 'GET',
    path: '/v1/admin/source/cost-versions',
    handler: (request) => ok(costVersionsOf(request.query.get('source_no') ?? 'A-001'))
  },
  {
    method: 'POST',
    path: '/v1/admin/source/cost-version',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body?.source_no || !body.version_no) return rejected('号源与版本号必填')
      if (!body.items_json) return rejected('成本明细必填')
      // 成本只对平台可见（§4.1），不接受前端指定可见范围。
      costVersionsOf(String(body.source_no)).push({
        source_no: String(body.source_no),
        channel_code: (body.channel_code as string | null) ?? null,
        version_no: String(body.version_no),
        effective_from: (body.effective_from as string | null) ?? '2026-12-10',
        items_json: String(body.items_json),
        status: 'PENDING',
        approved_by: null,
        visible_scope: 'PLATFORM'
      })
      return ok({ ok: true })
    }
  },

  // -------------------------------------------------- §8.1 五步路由决策
  {
    method: 'POST',
    path: '/v1/admin/route/decide',
    handler: (request) => {
      const body = request.body as { mch_no?: string; scene?: string } | null
      if (!body?.mch_no) return rejected('商户号必填')
      /*
       * 五步顺序不可调（§8.1）：①绑定 ②场景 ③可用性 ④限额 ⑤权重。
       * 每一步都要给出"淘汰了谁、为什么"，否则运营只会看到
       * "没有可用号源"而不知道从哪修。
       */
      return ok({
        mch_no: body.mch_no,
        scene: body.scene ?? 'NATIVE',
        selected: 'A-001',
        total_weight: 70,
        elapsed_ms: 12,
        steps: [
          {
            step: 1,
            name: '绑定过滤',
            entered: 4,
            passed: 3,
            eliminated: [{ source_no: 'A-004', reason: '该号源未与商户绑定' }]
          },
          {
            step: 2,
            name: '场景过滤',
            entered: 3,
            passed: 2,
            eliminated: [{ source_no: 'A-003', reason: '该号源未开通 NATIVE 场景（待回执）' }]
          },
          {
            step: 3,
            name: '可用性过滤',
            entered: 2,
            passed: 2,
            eliminated: []
          },
          {
            step: 4,
            name: '限额过滤',
            entered: 2,
            passed: 2,
            eliminated: []
          },
          {
            step: 5,
            name: '权重排序',
            entered: 2,
            passed: 1,
            eliminated: [{ source_no: 'A-002', reason: '权重较低（30bp 对 70bp）' }]
          }
        ],
        no_route_reason: null
      })
    }
  }
]
