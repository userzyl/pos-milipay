"""把一个「聚合页 + 多个自包含 Panel」拆成 N 个独立页面文件。

背景：V7 重构的用户裁决是「页内页签全部删除，功能只从侧栏进」。
因此每个功能必须是一个独立文件 + 独立路由 + 独立取数。

这个脚本只处理结构完全一致的场景（Panel 无 props、不依赖父组件状态）。
有 props 依赖的（如渠道的 4 个 Panel 需要 channels 列表）已在前面手工处理。

用法：python scripts/refactor/split-tabs.py
"""
import sys
from pathlib import Path

# (模块目录, [(页面子目录, 组件名, Panel 文件名, 标题, 一句话描述, 权限码表达式, 底部内容带三条)]
SPECS = [
    # ── 路由与流量（P-OP-05，4 个视角 4 个权限码） ────────────────
    (
        'route',
        'rules',
        'RouteRuleListPanel',
        '路由规则',
        '规则决定走哪条路。按优先级从高到低逐条比对场景、类目、金额区间与地域，命中即停。',
        "route.rule.read",
        [
            ('匹配顺序', '按优先级从高到低逐条比对，命中即停；没有命中任何规则时走默认通道。'),
            ('规则的生命周期', '停用后不再被匹配，但历史决策记录保留，可按单号回查当时命中了哪条。'),
            ('排查一笔交易', '用「决策查询」输入支付单号，能看到命中了哪条规则、走到哪个号源。'),
        ],
    ),
    (
        'route',
        'weights',
        'RouteWeightPanel',
        '号源权重',
        '同一个渠道下有多个号源时，靠权重决定流量怎么分。权重是相对值，不是百分比。',
        "route.weight.read",
        [
            ('权重的含义', '权重是相对值：两个号源各 60，就是各分一半；改成 90 和 30 就是 3:1。'),
            ('权重为 0 等于摘流', '权重设成 0 的号源不再接新交易，但不影响在途交易收敛。'),
            ('和降级的关系', '降级中的号源会被临时降到 0 权重，恢复后回到原权重，不需要手工改。'),
        ],
    ),
    (
        'route',
        'degrades',
        'RouteDegradePanel',
        '降级与恢复',
        '号源出问题时（成功率跌、超时、额度见底）自动或手动降级，把流量切走。这里看降级记录与恢复。',
        "route.degrade.read",
        [
            ('自动降级的触发条件', '成功率跌破阈值、连续超时、额度不足都会触发自动降级，具体阈值按渠道配置。'),
            ('恢复不自动', '降级可以自动，但恢复必须满足观察期且成功率回到阈值以上，避免反复抖动。'),
            ('手工降级要写原因', '人工降级必须填原因，否则事后无法判断"为什么当时切走了"。'),
        ],
    ),
    (
        'route',
        'decision',
        'RouteDecisionPanel',
        '决策查询',
        '给一个支付单号，看它当时走的是哪条规则、落到哪个号源、为什么。排查路由问题的唯一入口。',
        "route.decision.read",
        [
            ('输入什么', '输入完整支付单号可精确查；只知道商户号时按商户筛，再按时间缩小范围。'),
            ('能查到什么', '命中规则、候选号源、最终号源、每一步的过滤原因。'),
            ('查不到说明什么', '查不到不代表没发生——可能超出保留期，或这笔交易还没进入路由环节。'),
        ],
    ),
    # ── 风控与合规（P-OP-08，5 个视角 5 个权限码） ──────────────
    (
        'risk',
        'lists',
        'RiskListsPanel',
        '名单库',
        '名单是"这个主体不做"。黑名单直接拒绝，白名单免检，灰名单人工审核——与规则是两套独立机制。',
        "risk.list.read",
        [
            ('名单与规则的分工', '名单管"谁"，规则管"什么动作"。两者独立授权、独立留痕，不能互相替代。'),
            ('名单的生效是即时的', '加入黑名单后下一笔交易就会被拒，不需要等发布。'),
            ('移出名单要审批', '移出比加入更敏感，需审批并留档，防止被用来给违规主体放行。'),
        ],
    ),
    (
        'risk',
        'inspections',
        'RiskInspectionPanel',
        '巡检与评级',
        '定期巡检商户的经营行为并给出风险评级。评级影响后续的限额、结算周期与巡检频次。',
        "risk.inspection.read",
        [
            ('巡检的触发', '按周期自动巡检，也可针对单个商户手动发起。'),
            ('评级的用途', '评级越高，限额越宽、结算越快；评级下降会同时收紧这两项。'),
            ('评级调整可申诉', '商户可就评级提出申诉，申诉期内按原评级执行，不预先收紧。'),
        ],
    ),
    (
        'risk',
        'dispositions',
        'RiskDispositionPanel',
        '处置与报送',
        '确认风险后的动作：冻结、限额、清退，以及向监管报送。处置与报送是两件事，都要留痕。',
        "risk.disposition.read",
        [
            ('处置动作分级', '冻结最重（停止收款）、限额次之、加白提示最轻。按风险等级选，不要一律冻结。'),
            ('报送不等于处置', '报送是向监管报告，不改变业务状态；处置才是改变业务状态的动作。'),
            ('五动作需双人复核', '冻结、清退、扣划等资金相关处置需双人复核，单人无法完成。'),
        ],
    ),
    (
        'risk',
        'holds',
        'RiskHoldPanel',
        '司法保全',
        '法院或监管来函要求冻结特定主体或金额。这是外部强制动作，与平台主动处置不是同一条流程。',
        "risk.hold.read",
        [
            ('由外部来函触发', '必须有正式来函才可发起，来函编号与承办人必填。'),
            ('权限点独立', '发起与解除需要单独授权，不能与常规风险处置混用同一个权限码。'),
            ('解除也要凭来函', '解除保全同样需要来函依据，不允许平台单方面解除。'),
        ],
    ),
    # ── 平台治理（P-OP-11，拆出的独立页） ──────────────────────
    (
        'govern',
        'roles',
        'RolesPanel',
        '角色与权限',
        '角色是权限的集合。账号通过角色获得权限，而不是直接挂权限码，这样调岗时只改角色。',
        "gov.role.read",
        [
            ('内置角色不可改', '内置角色的权限集属岗位职责，改动会让既有账号静默获得新能力，因此锁死。'),
            ('权限码决定接口', '角色授权只决定"看到哪些菜单"，真正的接口权限仍由权限码校验。'),
            ('角色调整需审批', '提升权限的变更要走审批，降权可即时生效。'),
        ],
    ),
    (
        'govern',
        'approvals',
        'ApprovalsPanel',
        '审批中心',
        '所有需要签字的动作都在这里：费率、限额、注销、超额退款。通过只代表允许执行，不等于已生效。',
        "gov.approval.read",
        [
            ('通过 ≠ 生效', '通过只改单据状态；目标对象的变更由下游业务系统执行并回写结果。'),
            ('执行权与审批权分开', '批准"该不该做"的人不一定该有权限让改动落地，两个权限码分开。'),
            ('驳回必须写意见', '驳回意见会展示给申请人，是申诉与复核的唯一依据。'),
        ],
    ),
    (
        'govern',
        'act-as',
        'ActAsPanel',
        '代操作',
        '运维代替商户操作时使用。申请与批复两端都在场，且每一次代操作都记入审计日志。',
        "gov.actas.apply",
        [
            ('为什么需要代操作', '商户不会配置时，运维需要临时进入其视角完成配置，但不能持有商户密码。'),
            ('两端都在场', '申请与批复必须由不同的人完成，且有时效限制，过期自动失效。'),
            ('每次操作留痕', '代操作期间的每一步都记入审计日志，操作人记为"代 XXX 操作"。'),
        ],
    ),
    (
        'govern',
        'config',
        'GovernConfigPanel',
        '配置与公告',
        '平台级参数与对外公告。参数改动影响全局，公告是对商户可见的话术。',
        "gov.config.read",
        [
            ('参数改动影响全局', '平台参数（如默认结算周期、超时阈值）改动会影响所有租户，改前先确认影响面。'),
            ('公告有生效时间', '公告可预约生效与下线，避免半夜发公告没人看。'),
            ('配置项要有版本', '每次改动保留版本与操作人，回滚时能回到某个确定状态。'),
        ],
    ),
    (
        'govern',
        'alerts',
        'GovernAlertPanel',
        '告警与工单',
        '线上异常的告警与处理工单。告警负责"叫人"，工单负责"记下谁在处理、处理到哪一步"。',
        "gov.alert.read",
        [
            ('告警要能收敛', '同一根因的大量告警必须合并，否则值班会被淹没在重复消息里。'),
            ('工单要有责任人与时限', '没有责任人与时限的工单等于没有工单。'),
            ('处置过程留痕', '每一步处置都要留记录，事后复盘才有依据。'),
        ],
    ),
]


PAGE_TEMPLATE = '''<script setup lang="ts">
import {{ onMounted }} from 'vue'
import {{ CrudPage, PayPageState }} from '@pos-web/ui'
import {{ session }} from '@/stores/instance'
import {panel} from '../{panel_file}.vue'

/**
 * {title}（独立页面）。
 *
 * 从 `{origin}.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `{panel_file}.vue`。
 * 权限码 `{permission}` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('{permission}')

onMounted(() => {{
  /* 面板自己取数 */
}})
</script>

<template>
  <CrudPage
    title="{title}"
    description="{description}"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「{title}」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <{panel} v-else />

    <template #band>
{bands}
    </template>
  </CrudPage>
</template>

<style scoped>
.{css_prefix}-band__item {{
  display: flex;
  flex-direction: column;
  gap: 2px;
}}

.{css_prefix}-band__label {{
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}}

.{css_prefix}-band__hint {{
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}}
</style>
'''


def build(spec) -> tuple[Path, str]:
    module, sub, panel_file, title, desc, permission, bands = spec
    panel = panel_file
    css_prefix = f'{module}-{sub}'
    band_html = '\n'.join(
        f'''      <div class="{css_prefix}-band__item">
        <span class="{css_prefix}-band__label">{b_title}</span>
        <p class="{css_prefix}-band__hint">{b_hint}</p>
      </div>'''
        for b_title, b_hint in bands
    )
    content = PAGE_TEMPLATE.format(
        title=title,
        description=desc,
        permission=permission,
        panel=panel,
        panel_file=panel_file,
        origin={'route': 'RouteRulesView', 'risk': 'RiskRulesView', 'govern': 'GovernView'}[module],
        bands=band_html,
        css_prefix=css_prefix,
    )
    path = Path(f'apps/op/src/views/{module}/{sub}/{panel_file.replace("Panel", "View")}.vue')
    return path, content


def main() -> None:
    root = Path('.')
    created = []
    for spec in SPECS:
        path, content = build(spec)
        target = root / path
        target.parent.mkdir(parents=True, exist_ok=True)
        if target.exists():
            print('skip existing', target)
            continue
        target.write_text(content, encoding='utf-8')
        created.append(str(target))
    print(f'created {len(created)}:')
    for item in created:
        print('  +', item)


if __name__ == '__main__':
    main()
