import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DmEditPanel from './DmEditPanel.vue'
import { updateDirectCommon } from '@/api/dm-admin'

/**
 * 编辑与变更的五类字段边界（需求 §7.1.3）。
 *
 * 这里断言的不是"表单能填"，而是**边界**：
 * 哪类字段能直接改、哪类必须走审批、哪类根本不允许原地改。
 * 边界写错的后果比"少了编辑功能"严重得多——允许自助改主体等于允许换主体套用原协议。
 */
const authMock = vi.hoisted(() => ({ can: vi.fn(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/dm-admin', async () => {
  const actual = await vi.importActual<typeof import('@/api/dm-admin')>('@/api/dm-admin')
  return {
    ...actual,
    updateDirectCommon: vi.fn()
  }
})

function mountPanel(canUpdate = true) {
  return mount(DmEditPanel, {
    props: { open: true, mchNo: 'DM20260001', mchName: '示例直连商户', canUpdate }
  })
}

describe('DmEditPanel 编辑边界', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
  })

  it('五类字段都出现：通用 / 主体 / 结算账户 / 渠道签约商户号 / 费率', async () => {
    const wrapper = mountPanel()
    await flushPromises()
    const text = wrapper.text()
    for (const label of ['通用字段', '主体信息', '结算账户', '渠道签约商户号', '费率']) {
      expect(text).toContain(label)
    }
  })

  it('通用字段：直接改，并渲染可提交的保存按钮', async () => {
    const wrapper = mountPanel()
    await flushPromises()
    expect(wrapper.text()).toContain('可直接修改')
    expect(wrapper.text()).toContain('直接修改，留痕')
    expect(wrapper.findAll('button').map((btn) => btn.text())).toContain('保存通用字段')
  })

  it('主体信息：需审批，且明确"直连商户自助改会被拒"', async () => {
    const wrapper = mountPanel()
    await flushPromises()
    const subjectTab = wrapper
      .findAll('button')
      .find((btn) => btn.text() === '主体信息')
    expect(subjectTab).toBeTruthy()
    await subjectTab?.trigger('click')
    expect(wrapper.text()).toContain('需审批')
    expect(wrapper.text()).toContain('直连商户自助修改主体名称会被拒')
    // 关键：这一类没有任何输入框（不允许原地改）。
    expect(wrapper.findAll('.field input')).toHaveLength(0)
  })

  it('渠道签约商户号：换号 = 重新签约，不允许原地改', async () => {
    const wrapper = mountPanel()
    await flushPromises()
    const tab = wrapper.findAll('button').find((btn) => btn.text() === '渠道签约商户号')
    await tab?.trigger('click')
    expect(wrapper.text()).toContain('重新签约')
    expect(wrapper.text()).toContain('不允许原地改')
    expect(wrapper.findAll('.field input')).toHaveLength(0)
  })

  it('费率：审批通过不等于已生效', async () => {
    const wrapper = mountPanel()
    await flushPromises()
    const tab = wrapper.findAll('button').find((btn) => btn.text() === '费率')
    await tab?.trigger('click')
    expect(wrapper.text()).toContain('审批通过')
    expect(wrapper.text()).toContain('不等于')
  })

  it('保存通用字段时载荷只含可改字段，走 updateDirectCommon', async () => {
    vi.mocked(updateDirectCommon).mockReset()
    vi.mocked(updateDirectCommon).mockResolvedValue({ mch_no: 'DM20260001', note: '已更新' })
    const wrapper = mountPanel()
    await flushPromises()
    const inputs = wrapper.findAll('.field input')
    // 通用字段顺序：简称 / 联系人 / 电话 / 地址 / 备注
    await inputs[0]?.setValue('示例简称')
    await inputs[1]?.setValue('李四')
    await inputs[2]?.setValue('13900000000')
    const save = wrapper.findAll('button').find((btn) => btn.text() === '保存通用字段')
    await save?.trigger('click')
    await flushPromises()
    expect(updateDirectCommon).toHaveBeenCalledTimes(1)
    expect(vi.mocked(updateDirectCommon).mock.calls[0]?.[0]).toEqual({
      mch_no: 'DM20260001',
      short_name: '示例简称',
      contact_name: '李四',
      contact_mobile: '13900000000',
      address: undefined,
      remark: undefined
    })
    expect(wrapper.text()).toContain('已更新')
  })

  it('无通用编辑权限时：输入项与保存按钮都不出现（H4 只做减法）', async () => {
    const wrapper = mountPanel(false)
    await flushPromises()
    expect(wrapper.findAll('.field input')).toHaveLength(0)
    expect(wrapper.findAll('button').map((btn) => btn.text())).not.toContain('保存通用字段')
    expect(wrapper.text()).toContain('无通用编辑权限')
  })
})
