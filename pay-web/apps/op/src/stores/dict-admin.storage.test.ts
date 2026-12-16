import { beforeEach, describe, expect, it, vi } from 'vitest'
import { resolveDict } from '@pos-web/shared'
import { dictTypes, initDictOverrides, resetOverrides, saveDictType } from './dict-admin'

const STORAGE_KEY = 'pay-console:dict-overrides:v1'
const VERSION_KEY = 'pay-console:dict-overrides:v1:version'

describe('dict-admin 跨标签同步（P1）', () => {
  beforeEach(() => {
    localStorage.clear()
    resetOverrides()
    initDictOverrides()
  })

  it('写入覆写会自增版本戳（刷新/读取路径不写）', () => {
    const before = Number(localStorage.getItem(VERSION_KEY) ?? 0)
    saveDictType({
      kind: 'custom:foo',
      label: '测试类型',
      code: 'foo',
      custom: true,
      entries: []
    })
    expect(Number(localStorage.getItem(VERSION_KEY))).toBe(before + 1)
    expect(localStorage.getItem(STORAGE_KEY)).toBeTruthy()
  })

  it('收到其它标签页的 storage 事件后重新读取并注入 shared，且绝不回写', () => {
    const versionBefore = localStorage.getItem(VERSION_KEY)

    // 模拟另一个标签页写入了新覆写：先改 payload，再 bump 版本戳。
    const external = {
      channelType: {
        kind: 'channelType',
        label: '渠道类型（外部改）',
        code: 'channel_type',
        custom: false,
        entries: [{ code: 'WECHAT', label: '外部微信支付', tone: 'success', enabled: true }]
      }
    }
    localStorage.setItem(STORAGE_KEY, JSON.stringify(external))
    localStorage.setItem(VERSION_KEY, String(Number(versionBefore) + 1))

    const setItemSpy = vi.spyOn(Storage.prototype, 'setItem')
    window.dispatchEvent(new StorageEvent('storage', { key: VERSION_KEY }))
    expect(setItemSpy).not.toHaveBeenCalled()
    setItemSpy.mockRestore()

    // dictTypes 换了新引用，DictsView 的 computed 会自动重新读取
    expect(dictTypes.value.find((t) => t.kind === 'channelType')?.entries[0]?.label).toBe(
      '外部微信支付'
    )
    // shared 注入点也同步刷新：全站 resolveDict 立刻生效
    expect(resolveDict('channelType', 'WECHAT').label).toBe('外部微信支付')
  })

  it('与本页无关的 storage 事件被忽略，不触发重读', () => {
    const external = {
      channelType: {
        kind: 'channelType',
        label: '不应生效',
        code: 'channel_type',
        custom: false,
        entries: [{ code: 'WECHAT', label: '不应生效', tone: 'success', enabled: true }]
      }
    }
    localStorage.setItem(STORAGE_KEY, JSON.stringify(external))
    window.dispatchEvent(new StorageEvent('storage', { key: 'some:other:key' }))
    expect(resolveDict('channelType', 'WECHAT').label).not.toBe('不应生效')
  })
})
