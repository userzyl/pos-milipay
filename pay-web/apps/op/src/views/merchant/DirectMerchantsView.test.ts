import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DirectMerchantsView from './DirectMerchantsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/merchant', () => ({
  fetchAdminDirects: vi.fn(),
  fetchAdminDirectDetail: vi.fn()
}))

vi.mock('@/components/ExportButton.vue', () => ({
  default: {
    name: 'ExportButton',
    props: ['path', 'permission', 'exportType', 'label', 'query'],
    computed: {
      allowed(this: { permission: string }): boolean {
        return authMock.can(this.permission)
      }
    },
    template: '<button v-if="allowed" type="button" class="export-stub">{{ label }}</button>'
  }
}))

import { fetchAdminDirects } from '@/api/merchant'

const direct = {
  tenant_id: 't_1',
  mch_no: 'DM_001',
  mch_name: '直连商户',
  status: 'ACTIVE',
  settle_mode: 'DIRECT',
  channel_code: 'wxpay',
  combine_pay_enabled: 1
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-04 DirectMerchantsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchAdminDirects).mockReset()
  })

  it('渲染直连商户列表与合单标识', async () => {
    vi.mocked(fetchAdminDirects).mockResolvedValue(page([direct]))
    const wrapper = mount(DirectMerchantsView)
    await flushPromises()
    expect(wrapper.text()).toContain('DM_001')
    expect(wrapper.text()).toContain('已开通')
    expect(wrapper.text()).toContain('是')
  })

  it('空态说明"为什么空"，错误态给原因', async () => {
    vi.mocked(fetchAdminDirects).mockResolvedValue(page([]))
    const empty = mount(DirectMerchantsView)
    await flushPromises()
    // 需求 §18.2 第 5 条：空态不能只写"暂无数据"，必须说清为什么空、怎么才会有。
    // 直连商户只能由平台代建，因此空态的成因是"还没建档"，而不是"筛选错了"。
    expect(empty.text()).toContain('当前筛选条件下没有直连商户')
    expect(empty.text()).toContain('不提供自助注册')
    expect(empty.text()).not.toContain('暂无直连商户')

    vi.mocked(fetchAdminDirects).mockRejectedValue(new Error('直连查询失败'))
    const failed = mount(DirectMerchantsView)
    await flushPromises()
    expect(failed.text()).toContain('直连查询失败')
  })

  it('无页面权限显示无访问权限；无导出权限隐藏导出', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchAdminDirects).mockResolvedValue(page([direct]))
    const forbidden = mount(DirectMerchantsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'merchant.direct.export')
    const limited = mount(DirectMerchantsView)
    await flushPromises()
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('导出')
  })

  it('L3515：建档抽屉不渲染后端不存在的步骤；停用面板不渲染恢复', async () => {
    vi.mocked(fetchAdminDirects).mockResolvedValue(page([direct]))
    const wrapper = mount(DirectMerchantsView)
    await flushPromises()

    const create = wrapper.findAll('button').find((button) => button.text() === '建档')
    await create?.trigger('click')
    await flushPromises()
    const wizardText = wrapper.text()
    for (const unavailable of ['渠道签约', '独立结算配置', '能力开通', '账号初始化']) {
      expect(wizardText).not.toContain(unavailable)
    }
    expect(wizardText).toContain('提交建档')

    const terminate = wrapper.findAll('button').find((button) => button.text() === '停用/注销')
    await terminate?.trigger('click')
    await flushPromises()
    const panelText = wrapper.text()
    expect(panelText).not.toContain('确认恢复')
    expect(panelText).toContain('提交停用申请')
    expect(panelText).toContain('注销')
  })

  it('导出走统一导出任务链，路径与权限写死', async () => {
    vi.mocked(fetchAdminDirects).mockResolvedValue(page([direct]))
    const wrapper = mount(DirectMerchantsView)
    await flushPromises()
    const stub = wrapper.findComponent({ name: 'ExportButton' })
    expect(stub.exists()).toBe(true)
    expect(stub.props('path')).toBe('/v1/admin/dm/export')
    expect(stub.props('permission')).toBe('merchant.direct.export')
    expect(stub.props('query')).toMatchObject({ status: undefined, keyword: undefined })
  })
})
