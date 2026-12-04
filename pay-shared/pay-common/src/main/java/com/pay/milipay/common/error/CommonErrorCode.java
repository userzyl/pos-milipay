package com.pay.milipay.common.error;

/**
 * 框架级错误码。业务码只允许来自 02/13 已登记清单；此处仅收录跨模块使用的码。
 */
public enum CommonErrorCode implements ErrorCode {

    PARAM_MISSING("10100001", "必填参数缺失", 0, ErrorAction.NONE),
    AMOUNT_INVALID("10100002", "金额格式非法（非整数分/≤0）", 0, ErrorAction.NONE),
    AMOUNT_EXCEEDED("10100003", "金额超出平台单笔上限", 0, ErrorAction.NONE),
    APP_NOT_FOUND("10200001", "应用不存在或已停用", 0, ErrorAction.CONTACT_SUPPORT),
    MCH_INFO_INCOMPLETE("10200007", "商户资料不完整", 0, ErrorAction.CONTACT_SUPPORT),
    PAY_IDEMPOTENT_CONFLICT("10200008", "幂等冲突（同单号异参数）", 0, ErrorAction.NONE),
    RISK_REJECTED("10200012", "风控规则拒绝（名单/类目/频次/金额）", 0, ErrorAction.CONTACT_SUPPORT),
    CAPABILITY_NOT_ENABLED("10200013", "能力位未开通或当前环境不支持", 0, ErrorAction.CONTACT_SUPPORT),
    SIGN_INVALID("10300001", "应用密钥签名无效", 0, ErrorAction.NONE),
    IP_NOT_ALLOWED("10300002", "来源 IP 不在白名单", 0, ErrorAction.NONE),
    SIGN_ALG_NOT_SUPPORTED("10300003", "签名算法不支持或与应用配置不一致", 0, ErrorAction.NONE),
    ADAPTER_NOT_READY("10500001", "渠道适配器未注册或凭据未配置", 1, ErrorAction.RETRY),
    REFUND_EXCEED("20100002", "退款金额超可退基数", 0, ErrorAction.NONE),
    AUTH_DECLARATION_MISSING("70300004", "令牌缺失租户声明", 0, ErrorAction.NONE),
    AUTH_INVALID("70300005", "令牌已失效（改密/停用/降权）", 0, ErrorAction.NONE),
    TENANT_SUSPENDED("10200014", "租户停机（L4 停新交易）", 0, ErrorAction.CONTACT_SUPPORT),
    ONBOARD_TYPE_CONFLICT("10200015", "入驻方式判定冲突", 0, ErrorAction.CONTACT_SUPPORT),
    NO_PERMISSION("70300001", "无该功能权限", 0, ErrorAction.NONE),
    RESOURCE_NOT_FOUND("70300002", "资源不存在或无权访问（同形返回）", 0, ErrorAction.NONE),
    READONLY_WRITE_REJECTED("70300009", "只读模式下不允许写操作", 0, ErrorAction.NONE),
    ILLEGAL_STATE_TRANSITION("10500002", "状态机非法转移", 0, ErrorAction.CONTACT_SUPPORT),
    NO_ROUTE("10500003", "路由不可用（无可用号源）", 1, ErrorAction.RETRY),
    DEPENDENCY_UNAVAILABLE("80500001", "应用暂不可用（依赖故障）", 1, ErrorAction.RETRY),
    RATE_LIMITED("80500002", "限流拒绝", 1, ErrorAction.RETRY),
    INTERNAL_ERROR("80500005", "系统内部错误", 1, ErrorAction.RETRY);

    private final String code;
    private final String message;
    private final int retryFlag;
    private final ErrorAction action;

    CommonErrorCode(String code, String message, int retryFlag, ErrorAction action) {
        this.code = code;
        this.message = message;
        this.retryFlag = retryFlag;
        this.action = action;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public int retryFlag() {
        return retryFlag;
    }

    @Override
    public ErrorAction action() {
        return action;
    }
}
