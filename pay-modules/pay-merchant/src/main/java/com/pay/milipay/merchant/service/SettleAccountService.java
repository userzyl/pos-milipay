package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * F09：结算账户专用流程（申请 → 户名一致性 → 另一人复核 → T+1 生效）。
 *
 * <p>本期范围 = 需求 §5.2.1 的 ①户名一致性、④双人复核、⑤T+1 生效；四要素/小额打款/冷静期
 * 留给 S03。通用 CRUD 与直连更新接口不得直接改结算账户。</p>
 */
public interface SettleAccountService {

    record ApplyCommand(String tenantId, String ownerType, String ownerNo, String bankName,
                        String accountName, String accountNo, String operator, String remark) {
    }

    record ReviewCommand(String tenantId, String accountId, Long confirmationId, String operator) {
    }

    record AccountView(String accountId, String tenantId, String ownerType, String ownerNo,
                       String bankName, String accountNoMask, String status,
                       LocalDateTime effectiveAt, LocalDateTime reviewedAt, String verifyResult) {
    }

    /** 当前生效账户 + 待复核清单。 */
    record OwnerView(AccountView current, List<AccountView> pending) {
    }

    AccountView apply(ApplyCommand command);

    AccountView review(ReviewCommand command);

    /** 惰性生效：已复核且到 T+1 → 置 EFFECTIVE，旧版 DISABLED。 */
    AccountView current(String tenantId, String ownerType, String ownerNo);

    List<AccountView> listPending(String tenantId);

    OwnerView query(String tenantId, String ownerType, String ownerNo);
}
