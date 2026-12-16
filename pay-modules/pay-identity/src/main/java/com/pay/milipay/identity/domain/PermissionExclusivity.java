package com.pay.milipay.identity.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 权限互斥约束（§3.9 第 5 层、§3.11.4、§3.13.2）。
 *
 * <p>三类互斥：<b>提交与复核</b>、<b>成本与路由</b>、<b>密钥与其他</b>。
 * 命中即拒绝保存并说明冲突项，不允许"先授予再人工回收"——那等于默认放行。</p>
 *
 * <p>互斥判定的是"同一账号/同一角色最终持有的权限集合"，不是单次提交的参数；
 * 因此调用方必须传入合并后的全量集合。平台超管也不豁免：超管一人同时持有
 * 退款提交与复核时，退款可被单人闭环。</p>
 */
public final class PermissionExclusivity {

    /** 一组互斥关系：组内权限不得同时持有。 */
    public record Rule(String name, List<String> codes, String advice) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("提交与复核分离",
                    List.of("trade.refund.create", "trade.refund.write",
                            "finance.adjust.create", "finance.adjust.review",
                            "finance.payout.submit", "finance.payout.review",
                            "finance.withdraw.submit", "finance.withdraw.review"),
                    "提交人与复核人必须是不同自然人账号"),
            new Rule("成本与路由分离",
                    List.of("channel.cost.read", "channel.cost.write",
                            "route.rule.write", "route.weight.write",
                            "route.degrade.write"),
                    "能看/改成本的人不得同时改路由，避免用成本反推路由倾斜"),
            new Rule("密钥与其他分离",
                    List.of("merchant.app.key.reset", "channel.credential.write",
                            "channel.authtoken.write", "channel.config.write"),
                    "密钥类权限不得与业务配置、渠道配置同时持有"));

    private PermissionExclusivity() {
    }

    /**
     * 校验权限集合是否命中互斥。
     *
     * @param codes 合并后的全量权限码
     * @throws BizException 命中互斥，消息列出冲突项
     */
    public static void assertNoConflict(Collection<String> codes) {
        List<String> conflicts = conflicts(codes);
        if (!conflicts.isEmpty()) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "权限互斥冲突：" + String.join("；", conflicts) + "（§3.9）");
        }
    }

    /** 返回所有命中的冲突描述；空列表表示无冲突。 */
    public static List<String> conflicts(Collection<String> codes) {
        List<String> result = new ArrayList<>();
        if (codes == null || codes.isEmpty()) {
            return result;
        }
        for (Rule rule : RULES) {
            List<String> hit = rule.codes().stream().filter(codes::contains).toList();
            if (hit.size() >= 2) {
                result.add(rule.name() + " 同时持有 " + String.join("、", hit)
                        + "，应" + rule.advice());
            }
        }
        return result;
    }

    /** 供测试与文档展示的只读规则视图。 */
    public static List<Rule> rules() {
        return RULES;
    }

    /** 权限码 → 所属互斥组（无归属返回 null）。 */
    public static Rule ruleOf(String code) {
        return RULES.stream().filter(r -> r.codes().contains(code)).findFirst().orElse(null);
    }

    /** 互斥组名称 → 组内权限码，便于前端提示。 */
    public static Map<String, List<String>> ruleMap() {
        return RULES.stream().collect(java.util.stream.Collectors.toMap(
                Rule::name, Rule::codes, (a, b) -> a, java.util.LinkedHashMap::new));
    }
}
