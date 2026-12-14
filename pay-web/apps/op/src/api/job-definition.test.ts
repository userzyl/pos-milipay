import { beforeEach, describe, expect, it, vi } from 'vitest'
import { http } from './instance'
import {
  CATEGORY_OPTIONS,
  DIMENSION_OPTIONS,
  checkCron,
  copyJobDefinition,
  createJobDefinition,
  disableJobDefinition,
  disableNote,
  editJobDefinition,
  enableJobDefinition,
  executeJobDefinition,
  fetchJobDefinitionList,
  flagReason,
  jobConstraints,
  type JobCreatePayload,
  type JobDefinitionRow,
  type JobEditPayload
} from './job-definition'

/**
 * 任务定义两类守卫：
 * 1. 后端契约守卫——路径 / query / body 必须逐字匹配实测的 JobAdminController；
 * 2. 需求纪律守卫——5 位 cron、唯一职责、资金类双人，这些错误不能靠界面提示兜住。
 */

const getSpy = vi.spyOn(http, 'get')
const postSpy = vi.spyOn(http, 'post')

beforeEach(() => {
  getSpy.mockReset()
  postSpy.mockReset()
  getSpy.mockResolvedValue([] as never)
  postSpy.mockResolvedValue({} as never)
})

function job(overrides: Partial<JobDefinitionRow> = {}): JobDefinitionRow {
  return {
    job_code: 'T-01',
    job_name: '交易超时关单',
    category: 'TRADE',
    financial: false,
    dimension: 'CHANNEL',
    cron_expr: '0 */5 * * * ?',
    timeout_seconds: 600,
    retry_times: 2,
    retry_backoff_seconds: 60,
    alarm_group: 'pay-oncall',
    handbook_url: 'https://wiki.example.com/jobs/T-01',
    owner: 'ops.wang',
    status: 'ENABLED',
    exclusive_duty: null,
    remark: null,
    ...overrides
  }
}

const createPayload: JobCreatePayload = {
  job_code: 'T-01',
  job_name: '交易超时关单',
  category: 'TRADE',
  financial: false,
  dimension: 'CHANNEL',
  cron_expr: '0 */5 * * * ?',
  timeout_seconds: 600,
  retry_times: 2,
  retry_backoff_seconds: 60,
  alarm_group: 'pay-oncall',
  handbook_url: 'https://wiki.example.com/jobs/T-01',
  owner: 'ops.wang',
  remark: '',
  submitter: '',
  confirmer: ''
}

const editPayload: JobEditPayload = {
  job_code: 'T-01',
  cron_expr: '0 */10 * * * ?',
  timeout_seconds: 900,
  retry_times: 3,
  retry_backoff_seconds: 120,
  alarm_group: 'pay-oncall',
  owner: 'ops.li',
  op_no: 'OP-2026-001',
  submitter: '',
  confirmer: 'ops.li'
}

describe('六个端点的精确契约', () => {
  it('列表仍走 GET /definitions，筛选参数原样透传', async () => {
    await fetchJobDefinitionList({ keyword: '退款', status: 'ENABLED' })
    expect(getSpy).toHaveBeenCalledWith('/v1/admin/job/definitions', {
      keyword: '退款',
      status: 'ENABLED'
    })
  })

  it('新建走 /definition/create，body 是 CreateCommand 的 snake_case 全字段', async () => {
    await createJobDefinition(createPayload, 'key-create')
    expect(postSpy).toHaveBeenCalledTimes(1)
    expect(postSpy).toHaveBeenCalledWith('/v1/admin/job/definition/create', createPayload, {
      idempotencyKey: 'key-create'
    })
    const body = postSpy.mock.calls[0]?.[1] as Record<string, unknown>
    expect(Object.keys(body).sort()).toEqual(
      [
        'job_code',
        'job_name',
        'category',
        'financial',
        'dimension',
        'cron_expr',
        'timeout_seconds',
        'retry_times',
        'retry_backoff_seconds',
        'alarm_group',
        'handbook_url',
        'owner',
        'remark',
        'submitter',
        'confirmer'
      ].sort()
    )
    expect(body['category']).toBe('TRADE')
    expect(body['dimension']).toBe('CHANNEL')
    for (const legacy of [
      'job_group',
      'fund_related',
      'shard_dimension',
      'shard_total',
      'cron',
      'timeout_ms',
      'alert_group'
    ]) {
      expect(body).not.toHaveProperty(legacy)
    }
  })

  it('编辑走 /definition/edit，body 是 EditCommand 白名单，带 op_no、无 reason', async () => {
    await editJobDefinition(editPayload, 'key-edit')
    expect(postSpy).toHaveBeenCalledWith('/v1/admin/job/definition/edit', editPayload, {
      idempotencyKey: 'key-edit'
    })
    const body = postSpy.mock.calls[0]?.[1] as Record<string, unknown>
    expect(Object.keys(body).sort()).toEqual(
      [
        'job_code',
        'cron_expr',
        'timeout_seconds',
        'retry_times',
        'retry_backoff_seconds',
        'alarm_group',
        'owner',
        'op_no',
        'submitter',
        'confirmer'
      ].sort()
    )
    expect(body['op_no']).toBe('OP-2026-001')
    expect(body).not.toHaveProperty('reason')
    expect(body).not.toHaveProperty('dimension')
  })

  it('同一 job_code 的禁用/启用走不同端点，job_code 只在 query、无 status 字段', async () => {
    await disableJobDefinition('T-01', 'key-disable', { reason: '暂停' })
    await enableJobDefinition('T-01', 'key-enable', { confirmer: 'ops.li' })
    const calls = postSpy.mock.calls
    expect(calls).toHaveLength(2)
    const disableQuery = new URLSearchParams({ job_code: 'T-01', reason: '暂停' }).toString()
    const enableQuery = new URLSearchParams({ job_code: 'T-01', confirmer: 'ops.li' }).toString()
    expect(calls[0]?.[0]).toBe(`/v1/admin/job/definition/disable?${disableQuery}`)
    expect(calls[1]?.[0]).toBe(`/v1/admin/job/definition/enable?${enableQuery}`)
    expect(calls[0]?.[1]).toBeUndefined()
    expect(calls[1]?.[1]).toBeUndefined()
    expect(calls[0]?.[2]).toEqual({ idempotencyKey: 'key-disable' })
    expect(calls[1]?.[2]).toEqual({ idempotencyKey: 'key-enable' })
    for (const call of calls) {
      expect(call[0]).not.toContain('status=')
      expect(call[0]).not.toContain('/definitions/status')
    }
  })

  it('无可选参数时只带 job_code，不产生空值 query', async () => {
    await disableJobDefinition('T-01', 'key-1')
    await enableJobDefinition('T-01', 'key-2')
    expect(postSpy.mock.calls[0]?.[0]).toBe('/v1/admin/job/definition/disable?job_code=T-01')
    expect(postSpy.mock.calls[1]?.[0]).toBe('/v1/admin/job/definition/enable?job_code=T-01')
  })

  it('复制走 query source_job_code + new_job_code，不发送 body', async () => {
    await copyJobDefinition('T-01', 'T-02', 'key-copy')
    const query = new URLSearchParams({
      source_job_code: 'T-01',
      new_job_code: 'T-02'
    }).toString()
    expect(postSpy).toHaveBeenCalledWith(
      `/v1/admin/job/definition/copy?${query}`,
      undefined,
      { idempotencyKey: 'key-copy' }
    )
    const url = postSpy.mock.calls[0]?.[0] ?? ''
    const parsed = new URL(url, 'https://example.invalid')
    expect([...parsed.searchParams.keys()]).toEqual(['source_job_code', 'new_job_code'])
    expect(parsed.searchParams.get('job_code')).toBeNull()
    expect(parsed.searchParams.get('status')).toBeNull()
    expect(postSpy.mock.calls[0]?.[1]).toBeUndefined()
  })

  it('执行走 /job/execute，body 是 SNAKE_CASE 的 job_code + shard_no', async () => {
    vi.mocked(http.post).mockResolvedValue({ job_no: 'JR1', status: 'RUNNING' } as never)
    await executeJobDefinition({ job_code: 'JOB_D0_CLEAR', shard_no: 2 }, 'k-exec')
    expect(http.post).toHaveBeenCalledTimes(1)
    expect(http.post).toHaveBeenCalledWith(
      '/v1/admin/job/execute',
      { job_code: 'JOB_D0_CLEAR', shard_no: 2 },
      { idempotencyKey: 'k-exec' }
    )
  })

  it('不再调用任何被废弃的旧路径', async () => {
    await createJobDefinition(createPayload, 'k1')
    await editJobDefinition(editPayload, 'k2')
    await disableJobDefinition('T-01', 'k3')
    await enableJobDefinition('T-01', 'k4')
    await copyJobDefinition('T-01', 'T-02', 'k5')
    for (const call of postSpy.mock.calls) {
      expect(call[0]).not.toContain('/v1/admin/job/definitions/')
      expect(call[0]).not.toContain('/v1/admin/job/definition/status')
    }
  })
})

describe('字典与 cron 校验', () => {
  it('类别与分片维度用后端枚举，不残留 GOVERN / REVERSE 等旧值', () => {
    expect(CATEGORY_OPTIONS.map((item) => item.value)).toEqual([
      'FUND',
      'RECON',
      'TRADE',
      'NOTIFY',
      'ALERT',
      'MAINT'
    ])
    expect(DIMENSION_OPTIONS.map((item) => item.value)).toEqual([
      'CHANNEL',
      'MOD',
      'TENANT',
      'SINGLE'
    ])
  })

  it('标准 6 位 cron 通过', () => {
    expect(checkCron('0 */5 * * * ?').ok).toBe(true)
    expect(checkCron('0 30 2 * * ?').ok).toBe(true)
    expect(checkCron('0 0 * * * ?').ok).toBe(true)
  })

  it('5 位 cron 必须被拒——它会被解析成完全不同的触发时刻', () => {
    const result = checkCron('*/5 * * * *')
    expect(result.ok).toBe(false)
    expect(result.reason).toContain('6 位')
    expect(result.reason).toContain('5')
  })

  it('7 位、空串、非法字符都被拒', () => {
    expect(checkCron('0 0 0 * * * *').ok).toBe(false)
    expect(checkCron('').ok).toBe(false)
    expect(checkCron('   ').ok).toBe(false)
    const result = checkCron('0 0 2 * * 星期')
    expect(result.ok).toBe(false)
    expect(result.reason).toContain('星期')
  })
})

describe('派生约束（来源必须可追溯到后端字段）', () => {
  it('exclusive_duty 非空 → EXCLUSIVE_DUTY，financial → DUAL_PERSON', () => {
    expect(jobConstraints(job())).toEqual([])
    expect(jobConstraints(job({ exclusive_duty: 'REFUND' }))).toEqual(['EXCLUSIVE_DUTY'])
    expect(jobConstraints(job({ financial: true }))).toEqual(['DUAL_PERSON'])
    expect(jobConstraints(job({ exclusive_duty: 'REFUND', financial: true }))).toEqual([
      'EXCLUSIVE_DUTY',
      'DUAL_PERSON'
    ])
  })

  it('空白 exclusive_duty 不产生假约束', () => {
    expect(jobConstraints(job({ exclusive_duty: '   ' }))).toEqual([])
  })

  it('每条约束都有解释后果的中文原因，未知标记不吞信息', () => {
    expect(flagReason('EXCLUSIVE_DUTY')).toContain('拒绝停用')
    expect(flagReason('DUAL_PERSON')).toContain('双人')
    expect(flagReason('DUAL_PERSON')).toContain('审批单号')
    expect(flagReason('SOMETHING_NEW')).toBe('SOMETHING_NEW')
  })

  it('停用提示说明服务端会做最终判定，不伪造硬拦截', () => {
    expect(disableNote(job())).toContain('服务端')
    expect(disableNote(job({ exclusive_duty: 'REFUND' }))).toContain('REFUND')
  })
})
