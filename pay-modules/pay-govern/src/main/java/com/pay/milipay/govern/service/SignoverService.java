package com.pay.milipay.govern.service;

import com.pay.milipay.govern.domain.lifecycle.MerchantSignover;
import java.util.List;

/**
 * §5.5.9（第 1709–1718 行）商户转签与服务商退出承接。
 *
 * <p>转签不是迁移：必须换服务商、重新进件生成新子商户号；
 * 第 4 条"在途归属"文档标注待业务确认，本接口只落备注不做硬校验。</p>
 */
public interface SignoverService {

    /** 转签单视图。 */
    record SignoverView(String signoverNo, String tenantId, String mchNo, String originSpNo,
                        String newSpNo, String newSourceNo, String newSubMchNo, String status,
                        boolean forced, String inFlightOwner, String inFlightNote,
                        String originRejectNote) {
    }

    /**
     * 创建转签单（DRAFT）。六条规则在 {@link MerchantSignover#validate} 里校验。
     */
    SignoverView create(String signoverNo, MerchantSignover.Request request, String operator);

    /** 三方确认齐全且审批通过后生效；同时把历史归属快照冻结。 */
    SignoverView complete(String signoverNo, String approvalNo, String operator);

    SignoverView detail(String signoverNo);

    List<SignoverView> listByOriginSp(String originSpNo, String status);

    /**
     * 服务商清退前置（第 1717 行）：还有未完成转签/注销的商户时不得清退。
     *
     * @param originSpNo 原服务商号
     */
    void assertClearanceAllowed(String originSpNo);
}
