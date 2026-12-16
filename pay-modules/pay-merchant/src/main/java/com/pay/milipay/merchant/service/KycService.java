package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/** CHN-07：KYC 尽调、受益所有人识别、名单筛查与风险初评。 */
public interface KycService {

    record OwnerInput(String name, String idType, String idNo, String nationality,
                      Integer ownershipBp, Boolean controller) {
    }

    record SubmitCommand(String tenantId, String mchNo, String spNo, String legalName,
                         String legalIdType, String legalIdNo, String contactName,
                         String contactPhone, List<OwnerInput> owners, String operator) {
    }

    record OwnerView(Long id, String name, String idType, String idTail, String nationality,
                     int ownershipBp, boolean controller, String screeningStatus,
                     String screeningRef) {
    }

    record RiskView(String assessmentNo, int score, String riskLevel, String factorsJson,
                    String conclusion, String status, LocalDateTime assessedAt,
                    LocalDateTime nextReviewAt) {
    }

    record KycView(String kycNo, String tenantId, String mchNo, String spNo, String legalName,
                   String legalIdType, String legalIdTail, String status, String screeningStatus,
                   String screeningRef, String riskLevel, String conclusion,
                   String rejectReason, LocalDateTime submittedAt, String reviewedBy,
                   LocalDateTime reviewedAt, LocalDateTime nextReviewAt,
                   List<OwnerView> owners, RiskView risk) {
    }

    KycView submit(SubmitCommand command);

    KycView approve(String tenantId, String mchNo, String reviewer, String conclusion);

    KycView reject(String tenantId, String mchNo, String reason, String reviewer);

    KycView detail(String tenantId, String mchNo);

    /** 未通过 KYC 时抛 MCH_INFO_INCOMPLETE，调用方不得放行交易/转正。 */
    void requireApproved(String tenantId, String mchNo);

    /** 复评任务：把到期的 APPROVED 置为 REVIEW_DUE，返回条数。 */
    int markReviewsDue(LocalDateTime now);
}
