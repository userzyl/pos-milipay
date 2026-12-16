package com.pay.milipay.identity.domain;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 数据域校验（§3.9 第 4 层、§3.11.4）。
 *
 * <p>六档是落库口径；令牌 `DataScope` 仍只有四档，SELF/DEPT 是"在授予者范围内再收窄"。
 * 三条硬约束：范围只收窄不放宽；范围不由请求参数指定；取不到范围即拒绝。</p>
 */
public final class DataScopePolicy {

    public static final String PLATFORM = "PLATFORM";
    public static final String SERVICE_PROVIDER = "SERVICE_PROVIDER";
    public static final String MERCHANT = "MERCHANT";
    public static final String DIRECT_MERCHANT = "DIRECT_MERCHANT";
    public static final String SELF = "SELF";
    public static final String DEPT = "DEPT";

    public static final Set<String> ALL = Set.of(PLATFORM, SERVICE_PROVIDER, MERCHANT,
            DIRECT_MERCHANT, SELF, DEPT);

    /** 操作者可授予的目标数据域；不在表内即拒绝。 */
    private static final Map<String, Set<String>> ASSIGNABLE = Map.of(
            PLATFORM, ALL,
            SERVICE_PROVIDER, Set.of(SERVICE_PROVIDER, MERCHANT, SELF, DEPT),
            MERCHANT, Set.of(MERCHANT, SELF, DEPT),
            DIRECT_MERCHANT, Set.of(DIRECT_MERCHANT, SELF, DEPT));

    private DataScopePolicy() {
    }

    /** 归一化并校验取值；未知值直接拒绝，避免脏字符串进入 sys_user.data_scope。 */
    public static String normalize(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!ALL.contains(normalized)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "数据域只能是 PLATFORM/SERVICE_PROVIDER/MERCHANT/DIRECT_MERCHANT/SELF/DEPT");
        }
        return normalized;
    }

    /**
     * 授予者能否把账号设为目标数据域。
     *
     * @param operatorScope 操作者令牌内的数据域（四档）
     * @param targetScope   目标账号数据域（六档）
     * @throws BizException 目标域超出授予者范围
     */
    public static String assertAssignable(String operatorScope, String targetScope) {
        String operator = normalizeOperator(operatorScope);
        String target = normalize(targetScope);
        Set<String> allowed = ASSIGNABLE.get(operator);
        if (allowed == null || !allowed.contains(target)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "数据域只能收窄不能放宽：当前主体不能授予 " + target);
        }
        return target;
    }

    /** owner_type 与数据域不是同一枚举：SP/MCH/DIRECT/PLATFORM。 */
    public static String ownerTypeOf(String dataScope) {
        return switch (normalize(dataScope)) {
            case PLATFORM -> "PLATFORM";
            case SERVICE_PROVIDER -> "SP";
            case DIRECT_MERCHANT -> "DIRECT";
            default -> "MCH";
        };
    }

    private static String normalizeOperator(String scope) {
        String normalized = scope == null ? "" : scope.trim().toUpperCase(Locale.ROOT);
        if (!ASSIGNABLE.containsKey(normalized)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "取不到操作者数据域，拒绝访问");
        }
        return normalized;
    }
}
