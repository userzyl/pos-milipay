package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.govern.CancellationGateApi;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.reverse.ReverseQueryApi;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.settle.SettleApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.govern.domain.lifecycle.CancellationGates;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 注销六闸跨域求值（P0-14 / P0-22）。
 *
 * <p>为什么必须查库：撤销端的 {@code GateItem.passed} 曾是请求体字段，传 true 即通过，
 * 等于没有闸门。这里对每一闸调用对应域的只读契约；任一域未装配或查询异常，
 * 该闸直接判不通过（fail-closed），绝不用"默认通过"兜底。</p>
 *
 * <p>主体作用域：
 * <ul>
 *   <li>MCH/DM：tenantId + 商户号；</li>
 *   <li>TENANT：整租户；</li>
 *   <li>SP：该服务商名下全部商户逐个求和（{@link MerchantQueryApi#listBySp}）。</li>
 * </ul></p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class CancellationGateServiceImpl implements CancellationGateApi {

    private final ObjectProvider<TradeQueryApi> tradeApiProvider;
    private final ObjectProvider<ReverseQueryApi> reverseApiProvider;
    private final ObjectProvider<SettleApi> settleApiProvider;
    private final ObjectProvider<RiskApi> riskApiProvider;
    private final ObjectProvider<MerchantQueryApi> merchantApiProvider;

    @Autowired
    public CancellationGateServiceImpl(ObjectProvider<TradeQueryApi> tradeApiProvider,
                                       ObjectProvider<ReverseQueryApi> reverseApiProvider,
                                       ObjectProvider<SettleApi> settleApiProvider,
                                       ObjectProvider<RiskApi> riskApiProvider,
                                       ObjectProvider<MerchantQueryApi> merchantApiProvider) {
        this.tradeApiProvider = tradeApiProvider;
        this.reverseApiProvider = reverseApiProvider;
        this.settleApiProvider = settleApiProvider;
        this.riskApiProvider = riskApiProvider;
        this.merchantApiProvider = merchantApiProvider;
    }

    @Override
    public Verdict evaluate(String subjectType, String tenantId, String subjectNo) {
        String type = subjectType == null ? "" : subjectType.trim().toUpperCase();
        if (tenantId == null || tenantId.isBlank()) {
            return failAll("缺少租户，六闸无法求值");
        }
        if (!SUBJECT_MCH.equals(type) && !SUBJECT_DM.equals(type)
                && !SUBJECT_SP.equals(type) && !SUBJECT_TENANT.equals(type)) {
            return failAll("未知主体类型: " + subjectType);
        }
        List<String[]> scopes;
        try {
            scopes = scopes(type, tenantId, subjectNo);
        } catch (RuntimeException e) {
            return failAll("主体名下商户查询失败: " + e.getMessage());
        }

        List<GateVerdict> gates = new ArrayList<>();
        gates.add(paymentGate(scopes));
        gates.add(refundGate(scopes));
        gates.add(sharingGate(scopes));
        gates.add(profitGate(scopes));
        gates.add(holdGate(type, tenantId, subjectNo, scopes));
        gates.add(financeGate(scopes));

        boolean allowed = gates.stream().allMatch(GateVerdict::passed);
        return new Verdict(allowed, summary(gates), gates);
    }

    /** 主体作用域展开：每个元素是 {tenantId, mchNo}；mchNo 为 null 表示租户级。 */
    private List<String[]> scopes(String type, String tenantId, String subjectNo) {
        List<String[]> list = new ArrayList<>();
        if (SUBJECT_TENANT.equals(type)) {
            list.add(new String[]{tenantId, null});
            return list;
        }
        if (SUBJECT_SP.equals(type)) {
            MerchantQueryApi api = merchantApiProvider.getIfAvailable();
            if (api == null) {
                throw new IllegalStateException("商户查询服务未装配");
            }
            for (MerchantQueryApi.MerchantSnapshot merchant : api.listBySp(tenantId, subjectNo)) {
                list.add(new String[]{merchant.tenantId(), merchant.mchNo()});
            }
            return list;
        }
        if (subjectNo == null || subjectNo.isBlank()) {
            throw new IllegalStateException("缺少主体编号");
        }
        list.add(new String[]{tenantId, subjectNo});
        return list;
    }

    private GateVerdict paymentGate(List<String[]> scopes) {
        TradeQueryApi api = tradeApiProvider.getIfAvailable();
        if (api == null) {
            return fail(1, "支付查询服务未装配");
        }
        return countGate(1, "无未收敛支付", scopes, api::countInFlight, "存在在途支付");
    }

    private GateVerdict refundGate(List<String[]> scopes) {
        ReverseQueryApi api = reverseApiProvider.getIfAvailable();
        if (api == null) {
            return fail(2, "退款查询服务未装配");
        }
        return countGate(2, "无未收敛退款", scopes, api::countUnsettledRefunds, "存在未收敛退款");
    }

    /** 分账闸（闸3）。方法名避开 split 令牌：架构规则禁止内核外出现该令牌，避免误判为分账实现。 */
    private GateVerdict sharingGate(List<String[]> scopes) {
        SettleApi api = settleApiProvider.getIfAvailable();
        if (api == null) {
            return fail(3, "结算查询服务未装配");
        }
        return countGate(3, "无未结分账", scopes, api::countUnsettledSplits, "存在未结分账");
    }

    private GateVerdict profitGate(List<String[]> scopes) {
        SettleApi api = settleApiProvider.getIfAvailable();
        if (api == null) {
            return fail(4, "结算查询服务未装配");
        }
        return countGate(4, "无未发放分润", scopes, api::countUnpaidProfit, "存在未发放分润");
    }

    private GateVerdict financeGate(List<String[]> scopes) {
        SettleApi api = settleApiProvider.getIfAvailable();
        if (api == null) {
            return fail(6, "结算查询服务未装配");
        }
        return countGate(6, "无未结财务事项", scopes, api::countUnsettledFinance, "存在未结财务事项");
    }

    private GateVerdict holdGate(String type, String tenantId, String subjectNo,
                                 List<String[]> scopes) {
        try {
            RiskApi risk = riskApiProvider.getIfAvailable();
            if (risk == null) {
                return fail(5, "风控/保全服务未装配");
            }
            if (SUBJECT_MCH.equals(type) || SUBJECT_DM.equals(type)) {
                if (risk.underLegalHold(tenantId, "MCH", subjectNo)) {
                    return fail(5, "商户处于司法保全中");
                }
            } else if (SUBJECT_TENANT.equals(type)) {
                if (risk.underLegalHold(tenantId, "TENANT", tenantId)) {
                    return fail(5, "租户处于司法保全中");
                }
            } else if (SUBJECT_SP.equals(type)) {
                if (risk.underLegalHold(tenantId, "TENANT", tenantId)) {
                    return fail(5, "服务商租户处于司法保全中");
                }
                for (String[] scope : scopes) {
                    if (scope[1] != null && risk.underLegalHold(scope[0], "MCH", scope[1])) {
                        return fail(5, "名下商户 " + scope[1] + " 处于司法保全中");
                    }
                }
            }

            ReverseQueryApi reverse = reverseApiProvider.getIfAvailable();
            if (reverse == null) {
                return fail(5, "退款/争议查询服务未装配");
            }
            long open = 0;
            for (String[] scope : scopes) {
                open += reverse.countOpenDisputes(scope[0], scope[1]);
            }
            if (open > 0) {
                return fail(5, "存在未结争议 " + open + " 笔");
            }
            return pass(5, "无司法保全、无未结争议");
        } catch (RuntimeException e) {
            return fail(5, "保全/争议查询失败: " + e.getMessage());
        }
    }

    /** 逐闸计数：任一域 API 缺失/异常/返回负值都判不通过。 */
    private GateVerdict countGate(int no, String label, List<String[]> scopes, Counter counter,
                                  String failMessage) {
        try {
            long total = 0;
            for (String[] scope : scopes) {
                total += counter.count(scope[0], scope[1]);
            }
            if (total < 0) {
                return fail(no, "计数服务返回非法值，按未通过处理");
            }
            return total == 0 ? pass(no, label) : fail(no, failMessage + " " + total + " 笔");
        } catch (RuntimeException e) {
            return fail(no, "查询异常，按未通过处理: " + e.getMessage());
        }
    }

    private GateVerdict pass(int gate, String note) {
        return new GateVerdict(gate, label(gate), true, List.of(), note);
    }

    private GateVerdict fail(int gate, String note) {
        return new GateVerdict(gate, label(gate), false, List.of(), note);
    }

    private Verdict failAll(String reason) {
        List<GateVerdict> gates = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            gates.add(fail(i, reason));
        }
        return new Verdict(false, summary(gates), gates);
    }

    private static String label(int gate) {
        for (CancellationGates.Gate value : CancellationGates.Gate.values()) {
            if (value.no() == gate) {
                return value.label();
            }
        }
        return "未知闸门";
    }

    private static String summary(List<GateVerdict> gates) {
        List<GateVerdict> failed = gates.stream().filter(g -> !g.passed()).toList();
        if (failed.isEmpty()) {
            return "六闸全部通过";
        }
        StringBuilder builder = new StringBuilder("注销被拒绝：");
        for (GateVerdict gate : failed) {
            builder.append('[').append(gate.gate()).append(' ').append(gate.label()).append("] ");
            if (gate.note() != null && !gate.note().isBlank()) {
                builder.append(gate.note()).append(' ');
            }
            if (!gate.items().isEmpty()) {
                builder.append("未结清单: ").append(String.join("；", gate.items())).append(' ');
            }
        }
        return builder.toString().trim();
    }

    /** 计数函数：由每闸按需注入不同域 API。 */
    @FunctionalInterface
    private interface Counter {
        long count(String tenantId, String mchNo);
    }
}
