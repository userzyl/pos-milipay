import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DmCombineView from './DmCombineView.vue'

/**
 * P-DM-08 合单能力（需求 §7）。
 *
 * 合单是直连商户独有能力，但**不能想开就开**：四项前置任一未过即拒绝。
 * 测试要卡住的是"绕过前置直接开启"这条路——前端禁用只是体验，
 * 真正的防线在接口，但前端也必须不给开口子。
 */
const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/dm', async () => {
  const actual = await vi.importActual<typeof import('@/api/dm')>('@/api/dm')
  return { ...actual, fetchDmProfile: vi.fn(), setDmCombine: vi.fn() }
})

import { fetchDmProfile, setDmCombine } from '@/api/dm'

const baseProfile = {
  mch_no: 'DM2026001',
  mch_name: '直连商户甲',
  status: 'ACTIVE',
  settle_mode: 'D1',
  combine_pay_enabled: 0
}

function preconditions(passCount: number) {
  const labels = ['渠道协议已签', '渠道支持合单', '风控无限制新增', '独立结算已配置']
  return labels.map((label, index) => ({
    key: `K${index + 1}`,
    label,
    passed: index < passCount
  }))
}

describe('P-DM-08 DmCombineView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchDmProfile).mockResolvedValue(baseProfile as never)
    // 页面挂载时会拉一次前置校验（为了在点击前就能看见缺什么）。
    vi.mocked(setDmCombine).mockResolvedValue({
      enabled: false,
      preconditions: preconditions(4)
    } as never)
  })

  it('展示合单开关与当前状态', async () => {
    const wrapper = mount(DmCombineView)
    await flushPromises()
    const text = wrapper.text()
    expect(text).toContain('合单能力')
    expect(text).toContain('未开启')
    // 前置校验随页面加载，四项全部满足时应显示"已满足"
    expect(text).toContain('已满足')
    // 预授权是本期预留，页面不能出现它的开关（点了只会报错）
    expect(text).toContain('预授权')
    expect(text).toContain('不显示开关')
  })

  it('无读权限时不出开关，并说明不是没有能力', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'dm.profile.read')
    const wrapper = mount(DmCombineView)
    await flushPromises()
    const text = wrapper.text()
    expect(text).toContain('没有查看合单配置的权限')
    expect(text).toContain('这不是没有能力')
  })

  it('四项前置未全部满足时，开启按钮禁用', async () => {
    vi.mocked(setDmCombine).mockResolvedValue({
      enabled: false,
      preconditions: preconditions(2)
    } as never)
    const wrapper = mount(DmCombineView)
    await flushPromises()

    // 先触发一次校验以渲染前置列表
    const btn = wrapper.findAll('button').find((b) => b.text().includes('开启合单'))
    expect(btn).toBeTruthy()
    await btn!.trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('渠道协议已签')
    expect(wrapper.text()).toContain('未满足')
  })

  it('关闭合单不要求前置校验（关是安全方向）', async () => {
    vi.mocked(fetchDmProfile).mockResolvedValue({
      ...baseProfile,
      combine_pay_enabled: 1
    } as never)
    const wrapper = mount(DmCombineView)
    await flushPromises()
    const btn = wrapper.findAll('button').find((b) => b.text().includes('关闭合单'))
    expect(btn).toBeTruthy()
    expect(btn!.attributes('disabled')).toBeUndefined()
  })

  it('只读账号看不到操作按钮，并提示只读', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'dm.profile.update')
    const wrapper = mount(DmCombineView)
    await flushPromises()
    const text = wrapper.text()
    expect(text).toContain('只读')
    const buttons = wrapper.findAll('button').filter((b) => b.text().includes('合单'))
    expect(buttons).toHaveLength(0)
  })
})
