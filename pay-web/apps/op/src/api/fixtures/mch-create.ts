import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import {
  MCH_CREATE_STATUS,
  findForbiddenCategory,
  isLicenseNoFormat,
  type MchCreateResult
} from '../mch-create'

/**
 * 间连商户建档 fixtures（§6.3 第 ① 步「资料校验」）。
 *
 * 扮演后端，因此"同服务商下执照唯一"这条**必须真拦**：
 * 如果这里也只做提示性校验，页面看起来一切正常，但实际上从未验证过
 * 重复执照会不会被后端拒绝——这正是验收最容易漏的一类假绿。
 *
 * 注意唯一性的作用域：**同一服务商内唯一**（§6.3 ① 原文）。
 * 不同服务商代理同一主体是允许的（连锁品牌可被多家服务商代理），
 * 所以不能用全局唯一——那会误伤正常业务。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

interface MchDraft {
  mch_no: string
  tenant_id: string
  sp_no: string
  mch_name: string
  license_no: string
  legal_name: string
  contact_name: string
  contact_mobile: string
  category_code: string
  status: string
  created_at: string
}

/** 已存在的执照占用：key = `${sp_no}::${license_no}`。 */
const LICENSE_OWNER = new Map<string, string>()

/** 种子商户的执照号不可知（种子未存该字段），因此预置几条占用用于演示重复拦截。 */
LICENSE_OWNER.set('SP20260001::91110108MA01CD9E1F', 'M202600001')
LICENSE_OWNER.set('SP20260001::91310101MA1GH2J3K4', 'M202600002')

const DRAFTS = new Map<string, MchDraft>()
let seq = 900

function normalizeLicense(value: string): string {
  return value.trim().toUpperCase()
}

export const mchCreateFixtureRoutes: readonly FixtureRoute[] = [
  {
    method: 'POST',
    path: '/v1/admin/mch/create',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')

      // ---- 必填（§6.3 ①：执照/身份证唯一 + 类目非禁入，前置是字段齐全）
      const spNo = String(body['sp_no'] ?? '').trim()
      const mchName = String(body['mch_name'] ?? '').trim()
      const licenseNo = normalizeLicense(String(body['license_no'] ?? ''))
      const legalName = String(body['legal_name'] ?? '').trim()
      const contactName = String(body['contact_name'] ?? '').trim()
      const contactMobile = String(body['contact_mobile'] ?? '').trim()
      const categoryCode = String(body['category_code'] ?? '').trim()

      const missing: string[] = []
      if (!spNo) missing.push('归属服务商')
      if (!mchName) missing.push('商户名称')
      if (!licenseNo) missing.push('统一社会信用代码')
      if (!legalName) missing.push('法人姓名')
      if (!contactName) missing.push('联系人')
      if (!contactMobile) missing.push('联系人手机号')
      if (!categoryCode) missing.push('经营类目')
      if (missing.length > 0) {
        return rejected(`建档被拒：缺少必填项 ${missing.join('、')}。第 ① 步资料校验不通过。`)
      }

      // ---- 执照格式
      if (!isLicenseNoFormat(licenseNo)) {
        return rejected('建档被拒：统一社会信用代码格式不正确（应为 18 位数字/大写字母）')
      }

      // ---- 类目禁入：只能拒绝，不能警告后放行。
      const forbidden = findForbiddenCategory(categoryCode)
      if (forbidden) {
        return rejected(
          `建档被拒：经营类目「${forbidden.name}」为禁入类目——${forbidden.reason}。` +
            '禁入类目的受理本身可能构成违规，不是风控偏好问题，不予放行。'
        )
      }

      // ---- 同服务商下执照唯一（这条必须真拦）
      const key = `${spNo}::${licenseNo}`
      const occupiedBy = LICENSE_OWNER.get(key)
      if (occupiedBy) {
        return rejected(
          `建档被拒：该统一社会信用代码在服务商 ${spNo} 下已存在商户 ${occupiedBy}（§6.3 ① 同服务商下执照唯一）。` +
            '若确属同一主体，请直接在该商户下办理变更，不要重复建档。'
        )
      }

      seq += 1
      const mchNo = `M2026${String(seq).padStart(5, '0')}`
      const draft: MchDraft = {
        mch_no: mchNo,
        tenant_id: `t${seq}`,
        sp_no: spNo,
        mch_name: mchName,
        license_no: licenseNo,
        legal_name: legalName,
        contact_name: contactName,
        contact_mobile: contactMobile,
        category_code: categoryCode,
        // 建档只到第 ① 步：草稿，尚未进入渠道流程。
        status: MCH_CREATE_STATUS,
        created_at: new Date().toISOString()
      }
      DRAFTS.set(mchNo, draft)
      LICENSE_OWNER.set(key, mchNo)

      const result: MchCreateResult = {
        mch_no: mchNo,
        tenant_id: draft.tenant_id,
        apply_no: `AP2026120${String(seq).padStart(3, '0')}`,
        status: draft.status,
        checks: [
          {
            item: '同服务商下执照唯一',
            passed: true,
            note: `${spNo} 下未发现相同统一社会信用代码`
          },
          { item: '经营类目非禁入', passed: true, note: `${categoryCode} 不在禁入清单内` },
          {
            item: '必填项齐全',
            passed: true,
            note: '名称 / 执照 / 法人 / 联系人 / 类目均已提供'
          }
        ],
        next_step:
          '档案已建立为草稿。后续第 ②–⑦ 步（渠道接口提交 → 超管确认二维码 → 扫码签约 → ' +
          '轮询审核 → 下发子商户号 → 绑定应用）依赖真实渠道对接，请到「服务商管理 → 代客进件」' +
          '按七步流程继续；本页不重复实现这些步骤。'
      }
      return ok(result)
    }
  }
]
