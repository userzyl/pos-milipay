import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchReconView from './MchReconView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({
  fetchMchReconBatches: vi.fn(),
  fetchMchReconDetail: vi.fn(),
  downloadMchReconCsv: vi.fn()
}))
vi.mock('@/api/download', () => ({ saveBlob: vi.fn() }))

import { downloadMchReconCsv, fetchMchReconBatches } from '@/api/mch'
import { saveBlob } from '@/api/download'

const batch = { batch_no: 'B_001', period: '2026-11-30', diff_count: 2, status: 'DIFF_PENDING' }

describe('P-MC-05 MchReconView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchReconBatches).mockReset()
  })

  it('渲染对账批次', async () => {
    vi.mocked(fetchMchReconBatches).mockResolvedValue([batch])
    const wrapper = mount(MchReconView)
    await flushPromises()
    expect(wrapper.text()).toContain('B_001')
    expect(wrapper.text()).toContain('有差异')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchMchReconBatches).mockResolvedValue([])
    const empty = mount(MchReconView)
    await flushPromises()
    expect(empty.text()).toContain('暂无对账批次')

    vi.mocked(fetchMchReconBatches).mockRejectedValue(new Error('对账失败'))
    const failed = mount(MchReconView)
    await flushPromises()
    expect(failed.text()).toContain('对账失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(MchReconView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })

  it('下载对账单走 download 通道并带批次号', async () => {
    vi.mocked(fetchMchReconBatches).mockResolvedValue([batch])
    vi.mocked(downloadMchReconCsv).mockResolvedValue(new Blob(['a,b']))
    const wrapper = mount(MchReconView)
    await flushPromises()
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '下载')
      ?.trigger('click')
    await flushPromises()
    expect(vi.mocked(downloadMchReconCsv)).toHaveBeenCalledWith('B_001')
    expect(vi.mocked(saveBlob)).toHaveBeenCalledTimes(1)

    authMock.can.mockImplementation((code: string) => code !== 'mch.recon.download')
    const limited = mount(MchReconView)
    await flushPromises()
    expect(limited.findAll('button').map((item) => item.text())).not.toContain('下载')
  })
})
