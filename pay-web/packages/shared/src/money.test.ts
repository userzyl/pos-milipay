import { describe, expect, it } from 'vitest'
import { formatFen, formatMoney } from './money'

describe('money', () => {
  it('优先使用服务端 display', () => {
    expect(formatMoney({ display: '¥1,234.56', amountFen: 1 })).toBe('¥1,234.56')
  })

  it('无 display 时按整数分字符串换算，不做浮点除法', () => {
    expect(formatFen(123456)).toBe('1,234.56')
    expect(formatFen(5)).toBe('0.05')
    expect(formatFen(0)).toBe('0.00')
    expect(formatFen(-5)).toBe('-0.05')
    expect(formatFen(123456, false)).toBe('1234.56')
  })

  it('缺少 display 与 amountFen 时返回占位符', () => {
    expect(formatMoney({})).toBe('—')
  })

  it('非法分值拒绝换算', () => {
    expect(() => formatFen(1.5)).toThrow(TypeError)
    expect(() => formatFen(Number.MAX_SAFE_INTEGER + 1)).toThrow(TypeError)
  })

  it('分界值：0/1/99/100/101 都不丢位、不丢零', () => {
    // 这三个是最容易写出 `.5` `.05` `0.0` 这类错串的边界。
    expect(formatFen(0)).toBe('0.00')
    expect(formatFen(1)).toBe('0.01')
    expect(formatFen(99)).toBe('0.99')
    expect(formatFen(100)).toBe('1.00')
    expect(formatFen(101)).toBe('1.01')
  })

  it('千分位在每个 3 位边界正确，不出现多余逗号', () => {
    expect(formatFen(100000)).toBe('1,000.00')
    expect(formatFen(99999999)).toBe('999,999.99')
    expect(formatFen(100000000)).toBe('1,000,000.00')
    expect(formatFen(123456789012)).toBe('1,234,567,890.12')
  })

  it('负数带 ASCII 减号且位置正确（不出现 "1,234.56-"）', () => {
    expect(formatFen(-1)).toBe('-0.01')
    expect(formatFen(-123456)).toBe('-1,234.56')
    expect(formatFen(-100000000)).toBe('-1,000,000.00')
  })

  it('大额不丢精度（浮点除法会在这里出错）', () => {
    // 若实现用 fen/100，9007199254740991 会因双精度丢位而错。
    expect(formatFen(9007199254740991)).toBe('90,071,992,547,409.91')
  })

  it('display 为空串或纯空白时回退到整数分，不返回空', () => {
    expect(formatMoney({ display: '   ', amountFen: 12345 })).toBe('123.45')
    expect(formatMoney({ display: '', amountFen: 100 })).toBe('1.00')
    expect(formatMoney({ display: null, amountFen: 1 })).toBe('0.01')
  })

  it('自定义占位符生效，缺值时不用空串', () => {
    expect(formatMoney({}, { placeholder: '暂无' })).toBe('暂无')
    expect(formatMoney({ amountFen: null }, { placeholder: '待结算' })).toBe('待结算')
  })

  it('display 原样透传，不改写服务端口径（含货币符号与负号）', () => {
    expect(formatMoney({ display: '-￥1,234.56' })).toBe('-￥1,234.56')
    expect(formatMoney({ display: '0.00' })).toBe('0.00')
  })
})
