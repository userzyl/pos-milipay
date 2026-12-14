import { describe, expect, it } from 'vitest'

/**
 * 停用执行前的三道闸门（需求 §5.5、§6.13.2、AUD-18）。
 *
 * 这三道门的设计意图值得写下来，因为很容易被误改成"一道门"：
 * 1. **在途已逐笔确认**——注意它"不以清零为前置"。在途不必等到全部完结，
 *    但每笔必须有归属人，否则停用后这笔钱到了没人认领。
 * 2. **承接人已指定**——退款/对账/结算/分润四项各需岗位，缺一项不得进审批。
 * 3. **已到平台审批步**——审批通过才改状态（服务商无权直接停）。
 */
import { evaluateExecuteGates } from './deactivate'
import type { InTransitItem } from './deactivate'

function item(payNo: string, confirmed: boolean): InTransitItem {
  return {
    item_no: `IT-${payNo}`,
    pay_no: payNo,
    mch_no: 'M202600001',
    amount_fen: 6800,
    amount_display: '68.00',
    status: 'PROCESSING',
    created_at: '2026-12-08T10:00:00+08:00',
    confirmed
  } as InTransitItem
}

function gateOf(gates: readonly { key: string; passed: boolean; detail: string }[], key: string) {
  const hit = gates.find((gate) => gate.key === key)
  if (!hit) throw new Error(`缺少闸门 ${key}`)
  return hit
}

describe('停用执行闸门', () => {
  it('全部满足时三道门通过', () => {
    const gates = evaluateExecuteGates({
      currentStep: 6,
      inTransitItems: [item('P1', true), item('P2', true)],
      handoverDone: true
    })
    expect(gates.every((gate) => gate.passed)).toBe(true)
  })

  it('无在途单据时第一道门直接通过（不以清零为前置）', () => {
    const gates = evaluateExecuteGates({
      currentStep: 6,
      inTransitItems: [],
      handoverDone: true
    })
    const transit = gateOf(gates, 'in_transit')
    expect(transit.passed).toBe(true)
    expect(transit.detail).toContain('没有在途')
  })

  it('有未确认在途时第一道门不通过，并列出具体单号', () => {
    const gates = evaluateExecuteGates({
      currentStep: 6,
      inTransitItems: [item('P1', true), item('P2', false), item('P3', false)],
      handoverDone: true
    })
    const transit = gateOf(gates, 'in_transit')
    expect(transit.passed).toBe(false)
    expect(transit.detail).toContain('2 笔')
    // 必须点名单号：只说"有 2 笔未确认"，操作者还得自己去翻清单
    expect(transit.detail).toContain('P2')
    expect(transit.detail).toContain('P3')
  })

  it('在途全部确认但承接人未指定，仍不得进审批', () => {
    const gates = evaluateExecuteGates({
      currentStep: 6,
      inTransitItems: [item('P1', true)],
      handoverDone: false
    })
    expect(gateOf(gates, 'in_transit').passed).toBe(true)
    expect(gateOf(gates, 'handover').passed).toBe(false)
    // 承接人缺失必须点明是哪四项，否则不知道要去配什么
    expect(gateOf(gates, 'handover').detail).toContain('退款')
    expect(gateOf(gates, 'handover').detail).toContain('分润')
  })

  it('未到平台审批步（第 4 步及以前）不通过', () => {
    const gates = evaluateExecuteGates({
      currentStep: 4,
      inTransitItems: [],
      handoverDone: true
    })
    expect(gateOf(gates, 'step').passed).toBe(false)
  })

  it('刚好到第 5 步（审批步）即通过——边界不能写成 > 5', () => {
    const gates = evaluateExecuteGates({
      currentStep: 5,
      inTransitItems: [],
      handoverDone: true
    })
    expect(gateOf(gates, 'step').passed).toBe(true)
  })
})
