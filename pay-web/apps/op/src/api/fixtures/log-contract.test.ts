import { describe, expect, it } from 'vitest'
import { queryLogs, queryTrace, verifyChain, queryLogDetail } from './log'

describe('log fixture contract (temporary)', () => {
  it('reads category from pathParams/query and maps backend fields', () => {
    const page = queryLogs({
      query: new URLSearchParams({ size: '5', from: '2026-12-01T00:00', to: '2026-12-31T00:00' }),
      pathParams: { category: 'ACT_AS' }
    })
    expect(page.total).toBeGreaterThan(0)
    expect(page.list.length).toBeLessThanOrEqual(5)
    const row = page.list[0]!
    expect(row).toHaveProperty('operator')
    expect(row).toHaveProperty('target_ref')
    expect(row).toHaveProperty('occurred_at')
    expect(row).toHaveProperty('client_ip')
    expect(row).not.toHaveProperty('log_type')
    expect(row).not.toHaveProperty('detail_json')
  })

  it('supports legacy log_type/actor and backend trace/chain shapes', () => {
    expect(queryLogs(new URLSearchParams({ log_type: 'VIEW_AS', actor: 'admin' })).total).toBeGreaterThan(0)
    const trace = queryTrace('tr_fixture_log_1')
    expect(trace.nodes[0]).toHaveProperty('target_ref')
    expect(trace.nodes[0]).toHaveProperty('elapsed_ms')
    expect(trace.nodes[0]).not.toHaveProperty('step')
    expect(verifyChain(new URLSearchParams({ tenant_id: '0' })).intact).toBe(true)
    expect(verifyChain('0', '7').broken_at_log_no).toBe(7)
    expect(queryLogDetail('LG202612080001')).not.toBeNull()
  })
})
