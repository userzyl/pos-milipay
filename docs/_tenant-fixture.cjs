const fs=require('fs');
const f='pay-web/apps/op/src/api/fixtures/routes.ts';
let t=fs.readFileSync(f,'utf8');
const store = `interface FixtureRecord {
  [key: string]: unknown
}

const FIXTURE_PLANS: FixtureRecord[] = [
  {
    id: 1,
    plan_no: 'PLAN_STD',
    plan_name: '标准版',
    tier: 'STANDARD',
    quota_txn: 50000,
    quota_mch: 500,
    quota_source: 20,
    feature_json: null,
    menu_codes: null,
    sla_level: 'S1',
    support_level: '标准支持',
    price: 2990000,
    status: 'ACTIVE',
    price_fen: 2990000,
    price_display: '29,900.00',
    quota_qps: 200
  },
  {
    id: 2,
    plan_no: 'PLAN_PRO',
    plan_name: '专业版',
    tier: 'PRO',
    quota_txn: 300000,
    quota_mch: 3000,
    quota_source: 100,
    feature_json: null,
    menu_codes: null,
    sla_level: 'S2',
    support_level: '专属支持',
    price: 8990000,
    status: 'ACTIVE',
    price_fen: 8990000,
    price_display: '89,900.00',
    quota_qps: 1000
  },
  {
    id: 3,
    plan_no: 'PLAN_TRIAL',
    plan_name: '试用版',
    tier: 'TRIAL',
    quota_txn: 1000,
    quota_mch: 20,
    quota_source: 3,
    feature_json: null,
    menu_codes: null,
    sla_level: 'S0',
    support_level: '社区支持',
    price: 0,
    status: 'ACTIVE',
    price_fen: 0,
    price_display: '0.00',
    quota_qps: 20
  },
  {
    id: 4,
    plan_no: 'PLAN_ENT',
    plan_name: '企业版',
    tier: 'ENTERPRISE',
    quota_txn: 2000000,
    quota_mch: 20000,
    quota_source: 500,
    feature_json: null,
    menu_codes: null,
    sla_level: 'S3',
    support_level: '专属团队',
    price: 29990000,
    status: 'ACTIVE',
    price_fen: 29990000,
    price_display: '299,900.00',
    quota_qps: 5000
  }
]

const FIXTURE_TENANTS: FixtureRecord[] = [
  {
    lifecycle_no: 'TL202601150001',
    tenant_id: 't100',
    tenant_name: 'A 公司（餐饮支付服务）',
    tenant_type: 'SERVICE_PROVIDER',
    contact_name: '张伟',
    contact_mobile: '13800138001',
    account_count: 20,
    status: 'ACTIVE',
    plan_no: 'PLAN_STD',
    plan_name: '标准版',
    trial_start_at: '2026-01-01 00:00:00',
    trial_end_at: null,
    expire_at: '2027-06-30 23:59:59',
    expire_date: '2027-06-30',
    activated_at: '2026-01-15 00:00:00',
    arrears_since: null,
    frozen_at: null,
    closed_at: null,
    purge_due_at: null,
    close_reason: null,
    onboard_channel: 'SALES',
    owner_staff: '王经理',
    remark: '重点服务商标杆客户',
    arrears_days: 0,
    degrade_level: 'L0'
  },
  {
    lifecycle_no: 'TL202612180002',
    tenant_id: 't101',
    tenant_name: 'B 公司（本地生活）',
    tenant_type: 'SERVICE_PROVIDER',
    contact_name: '李娜',
    contact_mobile: '13800138002',
    account_count: 5,
    status: 'TRIAL',
    plan_no: 'PLAN_TRIAL',
    plan_name: '试用版',
    trial_start_at: '2026-12-01 00:00:00',
    trial_end_at: '2026-12-31 23:59:59',
    expire_at: '2026-12-31 23:59:59',
    expire_date: '2026-12-31',
    activated_at: null,
    arrears_since: null,
    frozen_at: null,
    closed_at: null,
    purge_due_at: null,
    close_reason: null,
    onboard_channel: 'SELF',
    owner_staff: null,
    remark: null,
    arrears_days: 0,
    degrade_level: 'L0'
  },
  {
    lifecycle_no: 'TL202601150003',
    tenant_id: 't200',
    tenant_name: '张三火锅店',
    tenant_type: 'MERCHANT',
    contact_name: '张三',
    contact_mobile: '13900139001',
    account_count: 8,
    status: 'ACTIVE',
    plan_no: 'PLAN_STD',
    plan_name: '标准版',
    trial_start_at: '2026-01-01 00:00:00',
    trial_end_at: null,
    expire_at: '2027-03-31 23:59:59',
    expire_date: '2027-03-31',
    activated_at: '2026-01-15 00:00:00',
    arrears_since: null,
    frozen_at: null,
    closed_at: null,
    purge_due_at: null,
    close_reason: null,
    onboard_channel: 'SALES',
    owner_staff: '王经理',
    remark: null,
    arrears_days: 0,
    degrade_level: 'L0'
  },
  {
    lifecycle_no: 'TL202601150004',
    tenant_id: 't202',
    tenant_name: '王五便利店',
    tenant_type: 'MERCHANT',
    contact_name: '王五',
    contact_mobile: '13900139002',
    account_count: 3,
    status: 'ACTIVE',
    plan_no: 'PLAN_STD',
    plan_name: '标准版',
    trial_start_at: '2026-01-01 00:00:00',
    trial_end_at: null,
    expire_at: '2026-12-05 23:59:59',
    expire_date: '2026-12-05',
    activated_at: '2026-01-15 00:00:00',
    arrears_since: '2026-12-06 00:00:00',
    frozen_at: null,
    closed_at: null,
    purge_due_at: null,
    close_reason: null,
    onboard_channel: 'SELF',
    owner_staff: null,
    remark: '已进入宽限期',
    arrears_days: 3,
    degrade_level: 'L1'
  },
  {
    lifecycle_no: 'TL202601150005',
    tenant_id: 't203',
    tenant_name: '某物业公司',
    tenant_type: 'MERCHANT',
    contact_name: '赵六',
    contact_mobile: '13900139003',
    account_count: 2,
    status: 'FROZEN',
    plan_no: 'PLAN_STD',
    plan_name: '标准版',
    trial_start_at: '2026-01-01 00:00:00',
    trial_end_at: null,
    expire_at: '2026-11-20 23:59:59',
    expire_date: '2026-11-20',
    activated_at: null,
    arrears_since: '2026-11-21 00:00:00',
    frozen_at: '2026-12-10 00:00:00',
    closed_at: null,
    purge_due_at: null,
    close_reason: null,
    onboard_channel: 'IMPORT',
    owner_staff: '李经理',
    remark: null,
    arrears_days: 18,
    degrade_level: 'L4'
  }
]

function tenantPatch(body: Record<string, unknown>): Record<string, unknown> {
  const patch: Record<string, unknown> = {}
  for (const key of [
    'tenant_name', 'tenant_type', 'plan_no', 'contact_name', 'contact_mobile',
    'account_count', 'expire_at', 'expire_date', 'trial_end_at', 'onboard_channel',
    'owner_staff', 'remark', 'status'
  ]) {
    if (key in body) patch[key] = body[key]
  }
  return patch
}

`;
const marker='export const opFixtureRoutes: readonly FixtureRoute[] = [';
if(!t.includes('const FIXTURE_PLANS')){
  const i=t.indexOf(marker);
  t=t.slice(0,i)+store+t.slice(i);
}

const block = `  // ------------------------------------------------------------ SaaS
  {
    method: 'GET',
    path: '/v1/admin/govern/plans',
    handler: () => ok(FIXTURE_PLANS)
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/plans/detail',
    handler: (request) => {
      const planNo = request.query.get('plan_no') ?? ''
      const row = FIXTURE_PLANS.find((item) => String(item['plan_no']) === planNo)
      return row ? ok(row) : notFound('套餐不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/plans',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body || !body['plan_no'] || !body['plan_name']) return rejected('套餐号与名称必填')
      const planNo = String(body['plan_no'])
      const existing = FIXTURE_PLANS.find((item) => String(item['plan_no']) === planNo)
      if (existing) {
        Object.assign(existing, body)
        return ok(existing)
      }
      const row = { id: FIXTURE_PLANS.length + 1, status: 'ACTIVE', ...body }
      FIXTURE_PLANS.unshift(row)
      return ok(row)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/tenants',
    handler: (request) => {
      const page = Math.max(1, Number(request.query.get('page') ?? 1) || 1)
      const pageSize = Math.max(1, Number(request.query.get('page_size') ?? 20) || 20)
      const tenantId = request.query.get('tenant_id') ?? ''
      const planNo = request.query.get('plan_no') ?? ''
      const filtered = FIXTURE_TENANTS.filter(
        (row) =>
          (!tenantId || String(row['tenant_id'] ?? '').includes(tenantId)) &&
          matchKeyword(
            request.query.get('keyword'),
            String(row['tenant_name'] ?? ''),
            String(row['tenant_id'] ?? ''),
            String(row['contact_name'] ?? ''),
            String(row['contact_mobile'] ?? '')
          ) &&
          matchEnum(request.query.get('status'), String(row['status'] ?? '')) &&
          (!planNo || String(row['plan_no'] ?? '') === planNo)
      )
      const start = (page - 1) * pageSize
      const list = filtered.slice(start, start + pageSize)
      return ok({
        list,
        total: filtered.length,
        page,
        page_size: pageSize,
        has_more: start + pageSize < filtered.length
      })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/tenants/detail',
    handler: (request) => {
      const tenantId = request.query.get('tenant_id') ?? ''
      const row = FIXTURE_TENANTS.find((item) => String(item['tenant_id']) === tenantId)
      return row ? ok(row) : notFound('租户不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/tenants/create',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body || !body['tenant_id'] || !body['tenant_name']) {
        return rejected('租户编号与租户名称必填')
      }
      const tenantId = String(body['tenant_id']).trim()
      if (FIXTURE_TENANTS.some((item) => String(item['tenant_id']) === tenantId)) {
        return rejected('租户已存在')
      }
      const planNo = body['plan_no'] ? String(body['plan_no']) : null
      const plan = planNo ? FIXTURE_PLANS.find((item) => String(item['plan_no']) === planNo) : null
      if (planNo && !plan) return rejected('所选套餐不存在')
      const now = new Date().toISOString().slice(0, 19).replace('T', ' ')
      const row: FixtureRecord = {
        lifecycle_no: 'TL' + Date.now().toString().slice(-10),
        tenant_id: tenantId,
        tenant_type: 'MERCHANT',
        contact_name: null,
        contact_mobile: null,
        account_count: null,
        status: 'TRIAL',
        plan_no: planNo,
        plan_name: plan ? plan['plan_name'] : null,
        trial_start_at: now,
        trial_end_at: null,
        expire_at: null,
        expire_date: null,
        activated_at: null,
        arrears_since: null,
        frozen_at: null,
        closed_at: null,
        purge_due_at: null,
        close_reason: null,
        onboard_channel: 'SELF',
        owner_staff: null,
        remark: null,
        arrears_days: 0,
        degrade_level: 'L0',
        ...tenantPatch(body)
      }
      FIXTURE_TENANTS.unshift(row)
      return ok(row)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/tenants/update',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body || !body['tenant_id']) return rejected('租户编号必填')
      const tenantId = String(body['tenant_id']).trim()
      const row = FIXTURE_TENANTS.find((item) => String(item['tenant_id']) === tenantId)
      if (!row) return notFound('租户不存在')
      const patch = tenantPatch(body)
      const planNo = patch['plan_no']
      if (planNo) {
        const plan = FIXTURE_PLANS.find((item) => String(item['plan_no']) === String(planNo))
        if (!plan) return rejected('所选套餐不存在')
        patch['plan_name'] = plan['plan_name']
      }
      Object.assign(row, patch)
      return ok(row)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/tenants/delete',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body || !body['tenant_id']) return rejected('租户编号必填')
      const tenantId = String(body['tenant_id']).trim()
      const index = FIXTURE_TENANTS.findIndex((item) => String(item['tenant_id']) === tenantId)
      if (index < 0) return notFound('租户不存在')
      if (String(FIXTURE_TENANTS[index]?.['tenant_type'] ?? '') === 'PLATFORM') {
        return rejected('平台租户不可删除')
      }
      FIXTURE_TENANTS.splice(index, 1)
      return ok(true)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/tenants/close',
    handler: (request) => {
      const body = request.body as { tenant_id?: string; approval_no?: string } | null
      if (!body?.tenant_id) return rejected('租户编号必填')
      if (!body.approval_no) return rejected('注销需审批单号')
      const row = FIXTURE_TENANTS.find((item) => String(item['tenant_id']) === body.tenant_id)
      if (!row) return notFound('租户不存在')
      row['status'] = 'CLOSED'
      row['closed_at'] = new Date().toISOString().slice(0, 19).replace('T', ' ')
      row['close_reason'] = 'APPROVED:' + body.approval_no
      return ok(row)
    }
  },
`;
const start=t.indexOf('  // ------------------------------------------------------------ SaaS');
const degradeMatch=t.slice(start).match(/\{\r?\n\s*method: 'POST',\r?\n\s*path: '\/v1\/admin\/govern\/tenants\/degrade'/);
if(start>=0 && degradeMatch){
  const end=start+degradeMatch.index;
  t=t.slice(0,start)+block+t.slice(end);
} else { console.log('BLOCK MARKER MISS', start, !!degradeMatch); }

// remove close route from missing.ts to let routes.ts handle with fixture tenants
const mf='pay-web/apps/op/src/api/fixtures/missing.ts';
let mt=fs.readFileSync(mf,'utf8');
const before=mt.length;
mt=mt.replace(/\{\r?\n\s*method: 'POST',\r?\n\s*path: '\/v1\/admin\/govern\/tenants\/close',[\s\S]*?\r?\n  \},/, '');
if(mt.length===before) console.log('MISSING close not removed');
fs.writeFileSync(mf,mt);

// ALL_OP_PERMISSIONS additions
let added=false;
if(!t.includes("'saas.tenant.create'")){
  t=t.replace("  'saas.tenant.close',\n", "  'saas.tenant.close',\n  'saas.tenant.create',\n  'saas.tenant.update',\n  'saas.tenant.delete',\n  'saas.tenant.status',\n");
  added=t.includes("'saas.tenant.create'");
  if(!added){
    t=t.replace("  'saas.tenant.close',\r\n", "  'saas.tenant.close',\r\n  'saas.tenant.create',\r\n  'saas.tenant.update',\r\n  'saas.tenant.delete',\r\n  'saas.tenant.status',\r\n");
    added=t.includes("'saas.tenant.create'");
  }
}
console.log('added perms:', added);
fs.writeFileSync(f,t);
console.log('routes.ts patched, length', t.length);
