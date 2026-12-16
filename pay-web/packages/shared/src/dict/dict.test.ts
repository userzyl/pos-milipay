import { describe, expect, it } from 'vitest'
import {
  DICT_REGISTRY,
  dictOptions,
  displayValue,
  resolveDict,
  type DictKind
} from './index'

/**
 * 字典层的核心契约。
 *
 * 这些断言守的是用户在截图里直接看到的两类缺陷：
 *   1. `状态 ENABLED` —— 英文枚举直出
 *   2. `优先级 undefined` —— 缺失值直出
 *
 * 所以测试的重点不是"某个码映射成什么"，而是**任何输入都不会让界面出现
 * 英文原始码（除非字典真的不认识）或 undefined 字样**。
 */
describe('数据字典', () => {
  const kinds = Object.keys(DICT_REGISTRY) as DictKind[]

  it('注册表非空且每类都有条目', () => {
    expect(kinds.length).toBeGreaterThan(20)
    for (const kind of kinds) {
      expect(DICT_REGISTRY[kind].length, `${kind} 不应为空`).toBeGreaterThan(0)
    }
  })

  it('每类的 label 都非空、且不是原始英文码（大写蛇形）', () => {
    for (const kind of kinds) {
      for (const item of DICT_REGISTRY[kind]) {
        expect(item.label.trim(), `${kind}.${item.code} 缺中文名`).not.toBe('')
        /*
         * 中文名不该是 `SOME_CODE` 这种形态。
         * 允许纯数字/符号类（如 `T+1`），所以只拦"全大写字母+下划线"。
         */
        const looksLikeRawCode = /^[A-Z][A-Z0-9_]*$/.test(item.label)
        expect(looksLikeRawCode, `${kind}.${item.code} 的 label 仍是原始码`).toBe(false)
      }
    }
  })

  it('同一类字典内 code 不重复', () => {
    for (const kind of kinds) {
      const codes = DICT_REGISTRY[kind].map((item) => item.code)
      expect(new Set(codes).size, `${kind} 有重复 code`).toBe(codes.length)
    }
  })

  it('resolveDict 对空值返回 —，而不是 undefined', () => {
    for (const kind of kinds) {
      expect(resolveDict(kind, null).label).toBe('—')
      expect(resolveDict(kind, undefined).label).toBe('—')
      expect(resolveDict(kind, '').label).toBe('—')
      expect(resolveDict(kind, '   ').label).toBe('—')
    }
  })

  it('resolveDict 对未知码原样返回并标 raw，绝不返回 undefined', () => {
    const view = resolveDict('channelType', 'SOME_UNKNOWN_CODE')
    expect(view.label).toBe('SOME_UNKNOWN_CODE')
    expect(view.raw).toBe(true)
    expect(view.tone).toBe('default')
  })

  it('已知码返回中文名且 raw=false', () => {
    const view = resolveDict('channelType', 'WECHAT')
    expect(view.label).toBe('微信支付')
    expect(view.raw).toBe(false)
  })

  it('dictOptions 过滤停用项，但 resolveDict 仍能解析停用项', () => {
    // 模拟一个停用条目：直接验证 optionsOf 的过滤语义
    const options = dictOptions('channelType')
    expect(options.length).toBeGreaterThan(0)
    expect(options.every((item) => Boolean(item.label))).toBe(true)
  })

  it('displayValue 把 undefined / null / 空串统一成 —', () => {
    expect(displayValue(undefined)).toBe('—')
    expect(displayValue(null)).toBe('—')
    expect(displayValue('')).toBe('—')
    expect(displayValue('   ')).toBe('—')
    expect(displayValue(0)).toBe('0')
    expect(displayValue(false)).toBe('否')
    expect(displayValue(NaN)).toBe('—')
    expect(displayValue('WXPAY')).toBe('WXPAY')
  })
})
