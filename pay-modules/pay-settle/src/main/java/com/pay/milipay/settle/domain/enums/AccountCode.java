package com.pay.milipay.settle.domain.enums;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 会计科目白名单（02/17T §4.1.1）。
 *
 * <p>分录的 account_code 只能取本枚举的 15 个值；表外科目一律拒绝过账。
 * 新增/停用科目必须走 24 号变更流程并留 ADR，不得在迁移或代码里静默扩展。</p>
 */
public enum AccountCode {

    BANK_DEPOSIT("1001", "银行存款"),
    RESERVE_FUND("1002", "备付金"),
    OWN_FUND("1003", "自有资金"),
    RECEIVABLE_CHANNEL("1101", "应收渠道款"),
    RECEIVABLE_FEE("1121", "应收手续费"),
    PAYABLE_MERCHANT_SETTLE("2001", "应付商户结算款"),
    PAYABLE_PROVIDER_PROFIT("2002", "应付服务商分润"),
    PAYABLE_CHANNEL_COST("2003", "应付渠道成本"),
    PAYABLE_GUARANTEE("2004", "应付保证金"),
    PLATFORM_PROFIT("3001", "平台净利"),
    FEE_INCOME("4001", "手续费收入"),
    PENALTY_INCOME("4002", "罚没收入"),
    CHANNEL_COST("5001", "渠道成本"),
    PROFIT_EXPENSE("5002", "分润支出"),
    TAIL_DIFF("5901", "尾差过渡");

    private static final Map<String, AccountCode> BY_CODE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(AccountCode::code, Function.identity()));

    private final String code;
    private final String name;

    AccountCode(String code, String name) {
        this.code = code;
        this.name = name;
    }

    public String code() {
        return code;
    }

    public String displayName() {
        return name;
    }

    /** 校验并返回科目；表外 code 抛 IllegalArgumentException，由调用方转领域异常。 */
    public static AccountCode of(String code) {
        AccountCode found = code == null ? null : BY_CODE.get(code);
        if (found == null) {
            throw new IllegalArgumentException("unknown account_code: " + code);
        }
        return found;
    }

    public static boolean isValid(String code) {
        return code != null && BY_CODE.containsKey(code);
    }
}
