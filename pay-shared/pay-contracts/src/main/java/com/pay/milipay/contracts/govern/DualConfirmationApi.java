package com.pay.milipay.contracts.govern;

/**
 * 真双人确认契约（M07）：资金类动作必须由两个不同登录会话的人完成。
 *
 * <p>与"请求体里填一个复核人名字"的区别：确认人必须是真实登录账号，且确认会话不能是发起会话；
 * 场景 + 业务键 + 确认单号三者必须同时匹配，防止拿别的确认单复用。</p>
 */
public interface DualConfirmationApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 发起确认（第一人）。
     *
     * @param scene    场景码，如 JOB_EXECUTE / RECON_DIFF_HANDLE
     * @param bizKey   业务键（如 jobCode:yyyyMMddHH）
     * @param operator 发起人账号
     * @param summary  摘要（给确认人看）
     * @return 确认单 id
     */
    Long initiate(String scene, String bizKey, String operator, String summary);

    /**
     * 校验确认单已由"另一个人"批准。
     *
     * @param scene    场景码
     * @param bizKey   业务键
     * @param id       确认单 id；为空视为未确认
     * @param operator 本次操作人（不能与确认人相同）
     * @throws com.pay.milipay.common.error.BizException 未确认/不匹配/过期
     */
    void assertConfirmed(String scene, String bizKey, Long id, String operator);
}
