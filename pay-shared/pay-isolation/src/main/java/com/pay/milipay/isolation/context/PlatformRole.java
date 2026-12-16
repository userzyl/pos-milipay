package com.pay.milipay.isolation.context;

/**
 * PLATFORM 主体的受限角色（M04 / E-D-01）。
 *
 * <p>平台主体默认 {@link #SYSTEM}，保留任务与内部链路的既有能力；登录前入口与回调入口
 * 使用受限角色，只能访问白名单表，其余仍按"缺租户谓词"拒绝（fail-closed）。</p>
 */
public enum PlatformRole {

    /** 任务、内部链路：沿用改造前行为（可跨租户）。 */
    SYSTEM,

    /** 登录前入口：只允许 sys_user / login_fail_counter / login_log / user_session。 */
    AUTH_PRELOGIN,

    /** 渠道回调入口：只允许 callback_record + 受控的 pay_no → tenant_id 查询。 */
    CALLBACK
}
