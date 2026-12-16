package com.pay.milipay.merchant.service;

import java.util.List;

/**
 * 商户档案日常操作（§6.11.1 平台代建 / 通用编辑）。
 *
 * <p>与 {@link MerchantAdminService#createMerchant} 的分工：后者是存量入口（建档即
 * APPLYING，供旧调用方兼容）；本服务承接前端 {@code MchCreatePayload} 的
 * <b>只建档不激活</b> 语义——状态固定 DRAFT，后续必须走代客进件七步（§6.3）。</p>
 */
public interface MerchantProfileOpsService {

    /** §6.3 ① 建档入参。 */
    record DraftCommand(String spNo, String mchName, String licenseNo, String legalName,
                        String contactName, String contactMobile, String categoryCode,
                        String approvalNo, String operator) {
    }

    /** 逐项校验结论：查了什么、通过没有、为什么。 */
    record CheckItem(String item, boolean passed, String note) {
    }

    /** 前端 MchCreateResult。 */
    record DraftResult(String mchNo, String tenantId, String applyNo, String status,
                       List<CheckItem> checks, String nextStep) {
    }

    /** §6.11.1 允许的通用字段；主体信息（名称/类目）不在其中。 */
    record GeneralUpdate(String contactName, String contactPhone, String address,
                         String businessHours, String remark) {
    }

    /** 通用字段回显（只回白名单字段）。 */
    record GeneralProfile(String mchNo, String tenantId, String contactName, String contactPhone,
                          String address, String businessHours, String remark) {
    }

    /** 平台代建：无审批单号且非 draft 明确拒绝；成功返回 DRAFT。 */
    DraftResult createDraft(DraftCommand command, boolean draft);

    /** 通用编辑：只改联系人/电话/地址/经营时间/备注。 */
    GeneralProfile updateGeneral(String tenantId, String mchNo, GeneralUpdate update,
                                 String operator);

    /** 读取通用字段。 */
    GeneralProfile general(String tenantId, String mchNo);
}
