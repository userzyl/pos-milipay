import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DictsView from './DictsView.vue'
import { dictTypes, initDictOverrides, resetOverrides, saveDictType } from '@/stores/dict-admin'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

/**
 * 数据字典（标准后台 CRUD 版）交互测试：
 * 字典类型列表（查询 / 新增 / 修改 / 删除 / 恢复内置）+ 字典数据弹窗（数据 / 新增 / 修改 / 删除）。
 */
describe('DictsView 标准字典管理', () => {
  beforeEach(() => {
    localStorage.clear()
    resetOverrides()
    initDictOverrides()
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
  })

  it('渲染字典类型列表：名称 / 类型 / 状态 / 操作列，且按名称筛选', async () => {
    const wrapper = mount(DictsView)
    await flushPromises()
    expect(wrapper.text()).toContain('字典名称')
    expect(wrapper.text()).toContain('字典类型')
    expect(wrapper.text()).toContain('操作')
    const rowsBefore = wrapper.findAll('.pay-data-table__table tbody tr').length
    expect(rowsBefore).toBeGreaterThan(0)

    const nameInput = wrapper.find('.dict-query input[type="search"]')
    await nameInput.setValue('渠道类型')
    await flushPromises()
    const visibleRows = wrapper.findAll('.pay-data-table__table tbody tr')
    expect(visibleRows.length).toBeGreaterThan(0)
    expect(visibleRows.length).toBeLessThanOrEqual(rowsBefore)
    expect(wrapper.text()).toContain('渠道类型')
  })

  it('点「数据」打开字典数据弹窗，可新增并保存条目', async () => {
    const wrapper = mount(DictsView)
    await flushPromises()
    const first = dictTypes.value[0]!
    const dataBtn = wrapper.findAll('button').find((b) => b.text() === '数据')
    expect(dataBtn).toBeTruthy()
    await dataBtn!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain(`字典数据 · ${first.label}`)

    const addBtn = wrapper.findAll('button').find((b) => b.text() === '新增数据')
    await addBtn!.trigger('click')
    await flushPromises()
    const inputs = wrapper.findAll('.pay-modal .dict-form input')
    await inputs[0]!.setValue('测试标签')
    await inputs[1]!.setValue('TEST_CODE')
    await wrapper.find('.pay-modal .dict-form').trigger('submit')
    await flushPromises()
    const updated = dictTypes.value.find((t) => t.kind === first.kind)!
    expect(updated.entries.some((e) => e.code === 'TEST_CODE' && e.label === '测试标签')).toBe(true)
  })

  it('删除字典条目：取消不删除，确认后删除', async () => {
    const wrapper = mount(DictsView)
    await flushPromises()
    const first = dictTypes.value[0]!
    const entry = first.entries[0]!

    const dataBtn = wrapper.findAll('button').find((b) => b.text() === '数据')
    await dataBtn!.trigger('click')
    await flushPromises()

    const findDelete = () =>
      wrapper.findAll('.dict-data .pay-data-table__table tbody tr')[0]!.findAll('button')
        .find((b) => b.text() === '删除')!

    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false)
    await findDelete().trigger('click')
    await flushPromises()
    expect(
      dictTypes.value.find((t) => t.kind === first.kind)!.entries.some((e) => e.code === entry.code)
    ).toBe(true)

    confirmSpy.mockReturnValue(true)
    await findDelete().trigger('click')
    await flushPromises()
    expect(
      dictTypes.value.find((t) => t.kind === first.kind)!.entries.some((e) => e.code === entry.code)
    ).toBe(false)
    confirmSpy.mockRestore()
  })

  it('新增自定义字典类型并删除（需确认）', async () => {
    const wrapper = mount(DictsView)
    await flushPromises()
    const addType = wrapper.findAll('button').find((b) => b.text() === '新增')
    await addType!.trigger('click')
    await flushPromises()

    const fields = wrapper.findAll('.dict-form .dict-field input')
    await fields[0]!.setValue('收款场景')
    await fields[1]!.setValue('receipt_scene')
    await wrapper.find('.dict-form').trigger('submit')
    await flushPromises()
    expect(dictTypes.value.some((t) => t.code === 'receipt_scene')).toBe(true)

    // 通过查询过滤出自定义类型并点「删除」
    const codeInput = wrapper.findAll('.dict-query input[type="search"]')[1]!
    await codeInput.setValue('receipt_scene')
    await flushPromises()
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(true)
    const row = wrapper.findAll('.pay-data-table__table tbody tr').find((tr) =>
      tr.text().includes('收款场景')
    )
    expect(row).toBeTruthy()
    const delBtn = row!.findAll('button').find((b) => b.text() === '删除')
    await delBtn!.trigger('click')
    await flushPromises()
    expect(dictTypes.value.some((t) => t.code === 'receipt_scene')).toBe(false)
    confirmSpy.mockRestore()
  })

  it('恢复内置：确认后清空自定义类型', async () => {
    saveDictType({
      kind: 'custom:receiptScene',
      label: '收款场景',
      code: 'receipt_scene',
      custom: true,
      entries: []
    })
    const wrapper = mount(DictsView)
    await flushPromises()
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(true)
    const reset = wrapper.findAll('button').find((b) => b.text() === '恢复内置')
    await reset!.trigger('click')
    await flushPromises()
    expect(dictTypes.value.some((t) => t.code === 'receipt_scene')).toBe(false)
    expect(wrapper.text()).toContain('已恢复系统内置字典')
    confirmSpy.mockRestore()
  })

  it('修改字典类型：改名称后列表同步更新', async () => {
    const wrapper = mount(DictsView)
    await flushPromises()
    const first = dictTypes.value[0]!
    const editBtn = wrapper.findAll('.pay-data-table__table tbody tr')[0]!.findAll('button').find((b) => b.text() === '修改')
    await editBtn!.trigger('click')
    await flushPromises()
    const nameInput = wrapper.findAll('.dict-form .dict-field input')[0]!
    await nameInput.setValue('渠道类型（改）')
    await wrapper.find('.dict-form').trigger('submit')
    await flushPromises()
    expect(dictTypes.value.find((t) => t.kind === first.kind)!.label).toBe('渠道类型（改）')
  })
})
