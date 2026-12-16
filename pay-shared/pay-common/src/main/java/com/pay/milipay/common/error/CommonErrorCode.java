package com.pay.milipay.common.error;

/**
 * 框架级错误码。业务码只允许来自 02/13 已登记清单；此处仅收录跨模块使用的码。
 */
public enum CommonErrorCode implements ErrorCode {

    PARAM_MISSING("10100001", "必填参数缺失", 0, ErrorAction.NONE),
    PARAM_INVALID("10100005", "请求参数取值非法", 0, ErrorAction.NONE),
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
    /** F12 P2：锁定必须等剩余时间/人工解锁，标记可重试会误导客户端立即重放，改 retryable=0。 */
    AUTH_LOCKED("70300015", "登录已锁定", 0, ErrorAction.NONE),
    MFA_REQUIRED("70300011", "需要动态口令", 0, ErrorAction.NONE),
    MFA_CODE_INVALID("70300012", "动态口令错误或已失效", 0, ErrorAction.NONE),
    DUAL_CONFIRM_REQUIRED("70300014", "需要双人确认", 0, ErrorAction.NONE),
    TENANT_SUSPENDED("10200014", "租户停机（L4 停新交易）", 0, ErrorAction.CONTACT_SUPPORT),
    ONBOARD_TYPE_CONFLICT("10200015", "入驻方式判定冲突", 0, ErrorAction.CONTACT_SUPPORT),
    MCH_CHANNEL_NOT_REPORTED("10200016", "商户渠道报备未完成，暂不可交易", 0, ErrorAction.NONE),
    CHANNEL_PRODUCT_NOT_OPEN("10200017", "该渠道产品/场景未开通", 0, ErrorAction.NONE),
    /** F15 阶段 2：支付宝授权令牌失效，仅阻断对应商户的新交易。 */
    MCH_CHANNEL_TOKEN_INVALID("10200019", "支付宝授权已失效，请重新授权", 0, ErrorAction.NONE),
    SP_SUSPENDED("10200018", "服务商已停用，暂不可交易", 0, ErrorAction.CONTACT_SUPPORT),
    NO_PERMISSION("70300001", "无该功能权限", 0, ErrorAction.NONE),
    RESOURCE_NOT_FOUND("70300002", "资源不存在或无权访问（同形返回）", 0, ErrorAction.NONE),
    READONLY_WRITE_REJECTED("70300009", "只读模式下不允许写操作", 0, ErrorAction.NONE),
    ILLEGAL_STATE_TRANSITION("10500002", "状态机非法转移", 0, ErrorAction.CONTACT_SUPPORT),
    NO_ROUTE("10500003", "路由不可用（无可用号源）", 1, ErrorAction.RETRY),
    /** S02 §8.3 四分因：路由候选为空时按聚合 reason 分立返回，不得统一 NO_ROUTE。 */
    ROUTE_ALL_CHANNEL_UNAVAILABLE("10500004", "路由不可用：号源全部停用/维护", 0, ErrorAction.NONE),
    ROUTE_ALL_QUOTA_EXHAUSTED("10500005", "路由不可用：号源额度全部耗尽", 0, ErrorAction.NONE),
    ROUTE_ALL_SCENE_NOT_OPEN("10500006", "路由不可用：该场景全部未开通", 0, ErrorAction.NONE),
    /** S01 ⑥ / §11.1：渠道维护窗口内不可路由，与"全部停用"分开报，运营据此等待维护结束。 */
    ROUTE_CHANNEL_MAINTAIN("10500007", "路由不可用：渠道维护中", 1, ErrorAction.RETRY),
    MERCHANT_RESTRICTED("10500008", "商户被限制新增交易（风险处置生效中）", 0, ErrorAction.NONE),
    /**
     * S05/B-D-21：商户层限额超限（单笔/日/月），与平台单笔上限（AMOUNT_EXCEEDED）区分，
     * 商户处置动作不同（申请提额 vs 调低金额）。
     */
    MCH_LIMIT_EXCEEDED("10200020", "商户层限额超限（单笔/日/月取严后无余量）", 0, ErrorAction.NONE),
    /** 13 号别名表：商户未完成绑定（复用 10200006，MERCHANT_NOT_BOUND 同码）。 */
    MCH_NOT_BOUND("10200006", "商户未完成绑定，暂不可交易", 0, ErrorAction.NONE),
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
