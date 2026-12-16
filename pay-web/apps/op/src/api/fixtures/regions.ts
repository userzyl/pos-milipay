import type { FixtureResult, FixtureRoute } from '@pos-web/request'

/**
 * 地区数据（省 / 市 / 区三级）。
 *
 * ## 为什么要有这个
 *
 * 商户进件要填经营地址、门店要填所在城市、号源要按区域分配 ——
 * 这三处都需要**标准化的省市区**。之前这些字段都是自由文本：
 * 同一个地方能写出"广东/广东省/粤"三种，
 * 导致"按区域统计交易""按城市路由号源"这类事根本没法做。
 *
 * ## 为什么是 fixture（而不是后端接口）
 *
 * 后端是冻结面，没有 /v1/admin/region 端点。这里用国标行政区划的数据结构
 * 先把**数据模型与页面**立起来，后端接上时只换数据源、页面不动。
 *
 * ## 数据的真实性
 *
 * 收录的是真实存在的行政区划（省/市/区代码用国标 6 位码），但**不是全量**：
 * 只放了 6 个省的代表性城市与区县，够验证"级联选择"与"按区域筛选"两条链路。
 * 页面顶部要明示这是示例数据、正式环境由后端提供 —— 否则会有人拿它当权威清单。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

/** 地区节点（三级同构：靠 `level` 与 `parent_code` 建树）。 */
export interface RegionRow {
  /** 国标 6 位行政区划代码：省 2 位 + 市 2 位 + 区 2 位。 */
  readonly code: string
  readonly name: string
  readonly level: 1 | 2 | 3
  /** 上级代码；省级为空串。 */
  readonly parent_code: string
  /** 是否启用（停用的地区不再出现在新建地址的选择器里，但历史地址仍可显示）。 */
  readonly enabled: boolean
  /** 排序，决定下拉展示顺序。 */
  readonly sort_no: number
  /** 是否港澳台（影响证件与地址填写规则）。 */
  readonly sar: boolean
}

/**
 * 示例行政区划。
 *
 * 每个省给 1~2 个市、每个市给 2~3 个区，**刻意不全**：
 * 全量 3000+ 条塞进前端 bundle 不现实，真要全量必须走后端接口。
 */
const SEED: readonly RegionRow[] = [
  // ── 广东省（44）──
  { code: '440000', name: '广东省', level: 1, parent_code: '', enabled: true, sort_no: 1, sar: false },
  { code: '440100', name: '广州市', level: 2, parent_code: '440000', enabled: true, sort_no: 1, sar: false },
  { code: '440106', name: '天河区', level: 3, parent_code: '440100', enabled: true, sort_no: 1, sar: false },
  { code: '440104', name: '越秀区', level: 3, parent_code: '440100', enabled: true, sort_no: 2, sar: false },
  { code: '440305', name: '南山区', level: 3, parent_code: '440300', enabled: true, sort_no: 1, sar: false },
  { code: '440300', name: '深圳市', level: 2, parent_code: '440000', enabled: true, sort_no: 2, sar: false },
  { code: '440303', name: '罗湖区', level: 3, parent_code: '440300', enabled: true, sort_no: 2, sar: false },

  // ── 北京市（11）──
  { code: '110000', name: '北京市', level: 1, parent_code: '', enabled: true, sort_no: 2, sar: false },
  { code: '110100', name: '北京市', level: 2, parent_code: '110000', enabled: true, sort_no: 1, sar: false },
  { code: '110105', name: '朝阳区', level: 3, parent_code: '110100', enabled: true, sort_no: 1, sar: false },
  { code: '110108', name: '海淀区', level: 3, parent_code: '110100', enabled: true, sort_no: 2, sar: false },

  // ── 上海市（31）──
  { code: '310000', name: '上海市', level: 1, parent_code: '', enabled: true, sort_no: 3, sar: false },
  { code: '310100', name: '上海市', level: 2, parent_code: '310000', enabled: true, sort_no: 1, sar: false },
  { code: '310115', name: '浦东新区', level: 3, parent_code: '310100', enabled: true, sort_no: 1, sar: false },
  { code: '310101', name: '黄浦区', level: 3, parent_code: '310100', enabled: true, sort_no: 2, sar: false },

  // ── 浙江省（33）──
  { code: '330000', name: '浙江省', level: 1, parent_code: '', enabled: true, sort_no: 4, sar: false },
  { code: '330100', name: '杭州市', level: 2, parent_code: '330000', enabled: true, sort_no: 1, sar: false },
  { code: '330106', name: '西湖区', level: 3, parent_code: '330100', enabled: true, sort_no: 1, sar: false },
  { code: '330108', name: '滨江区', level: 3, parent_code: '330100', enabled: true, sort_no: 2, sar: false },

  // ── 四川省（51）──
  { code: '510000', name: '四川省', level: 1, parent_code: '', enabled: true, sort_no: 5, sar: false },
  { code: '510100', name: '成都市', level: 2, parent_code: '510000', enabled: true, sort_no: 1, sar: false },
  { code: '510104', name: '锦江区', level: 3, parent_code: '510100', enabled: true, sort_no: 1, sar: false },
  { code: '510107', name: '武侯区', level: 3, parent_code: '510100', enabled: true, sort_no: 2, sar: false },

  // ── 香港特别行政区（81）──
  { code: '810000', name: '香港特别行政区', level: 1, parent_code: '', enabled: true, sort_no: 6, sar: true },
  { code: '810100', name: '香港岛', level: 2, parent_code: '810000', enabled: true, sort_no: 1, sar: true },
  { code: '810101', name: '中西区', level: 3, parent_code: '810100', enabled: true, sort_no: 1, sar: true }
]

/** 可变状态：管理页的增删改改的是这一份，列表与选择器读同一份。 */
const REGIONS = new Map<string, RegionRow>(SEED.map((r) => [r.code, { ...r }]))

/** 对外行形状（与 RegionRow 一致，供列表直接渲染）。 */
export function regionRows(): readonly RegionRow[] {
  return [...REGIONS.values()].sort((a, b) => a.level - b.level || a.sort_no - b.sort_no || a.code.localeCompare(b.code))
}

/** 校验：地区代码必须是 6 位数字，且与 level 一致（省 0000 / 市 00 / 其余）。 */
function validateCode(code: string, level: number): string | null {
  if (!/^\d{6}$/.test(code)) return '地区代码必须是 6 位数字（国标行政区划代码）'
  const tail = code.slice(2)
  if (level === 1 && tail !== '0000') return '省级代码后四位必须是 0000'
  if (level === 2 && !/^\d{2}00$/.test(tail)) return '市级代码后两位必须是 00'
  if (level === 3 && /^\d{2}00$/.test(tail)) return '区县级代码不能以 00 结尾（那是市级代码）'
  return null
}

export const regionFixtureRoutes: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/admin/regions',
    handler: (request) => {
      const keyword = (request.query.get('keyword') ?? '').trim()
      const level = request.query.get('level')
      const parent = request.query.get('parent_code')
      const enabled = request.query.get('enabled')
      const rows = regionRows().filter((row) => {
        if (keyword && !row.name.includes(keyword) && !row.code.includes(keyword)) return false
        if (level && String(row.level) !== level) return false
        if (parent !== null && parent !== undefined && parent !== '' && row.parent_code !== parent) return false
        if (enabled === 'true' && !row.enabled) return false
        if (enabled === 'false' && row.enabled) return false
        return true
      })
      return ok(rows)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/regions/tree',
    handler: () => {
      /*
       * 级联选择器要的树形结构：省 → 市 → 区。
       * 只返回启用的节点 —— 停用的地区不该出现在新建地址的选择里。
       */
      const all = regionRows().filter((r) => r.enabled)
      const provinces = all.filter((r) => r.level === 1)
      return ok(
        provinces.map((p) => ({
          ...p,
          children: all
            .filter((c) => c.level === 2 && c.parent_code === p.code)
            .map((c) => ({
              ...c,
              children: all.filter((d) => d.level === 3 && d.parent_code === c.code)
            }))
        }))
      )
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/regions/save',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      const code = String(body['code'] ?? '').trim()
      const name = String(body['name'] ?? '').trim()
      const level = Number(body['level'] ?? 0)
      if (!name) return rejected('地区名称必填')
      if (![1, 2, 3].includes(level)) return rejected('层级只能是 1(省)/2(市)/3(区县)')
      const codeError = validateCode(code, level)
      if (codeError) return rejected(codeError)

      const parentCode = String(body['parent_code'] ?? '').trim()
      if (level === 1 && parentCode) return rejected('省级地区不应有上级')
      if (level > 1) {
        if (!parentCode) return rejected('市/区县必须指定上级地区')
        const parent = REGIONS.get(parentCode)
        if (!parent) return rejected(`上级地区 ${parentCode} 不存在`)
        if (parent.level !== level - 1) {
          return rejected('上级地区的层级必须比当前地区高一级')
        }
      }

      const existing = REGIONS.get(code)
      REGIONS.set(code, {
        code,
        name,
        level: level as 1 | 2 | 3,
        parent_code: parentCode,
        enabled: body['enabled'] === undefined ? true : Boolean(body['enabled']),
        sort_no: Number(body['sort_no'] ?? 0) || 0,
        sar: body['sar'] === undefined ? (existing?.sar ?? false) : Boolean(body['sar'])
      })
      return ok(REGIONS.get(code))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/regions/status',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const code = String(body?.['code'] ?? '').trim()
      const row = REGIONS.get(code)
      if (!row) return rejected('地区不存在')
      const nextEnabled = Boolean(body?.['enabled'])

      /*
       * 停用省级地区前必须先把下级全停掉。
       * 否则会出现"省停用了但市还启用着"—— 级联选择器会给出一个点不进去的市。
       */
      if (!nextEnabled) {
        const children = [...REGIONS.values()].filter((r) => r.parent_code === code && r.enabled)
        if (children.length > 0) {
          return rejected(`请先停用下级地区（还有 ${children.length} 个启用中）`)
        }
      }
      REGIONS.set(code, { ...row, enabled: nextEnabled })
      return ok(REGIONS.get(code))
    }
  }
]
