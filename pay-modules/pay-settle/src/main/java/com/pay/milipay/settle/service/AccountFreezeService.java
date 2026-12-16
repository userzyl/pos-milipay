package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.settle.AccountFreezeApi;

public interface AccountFreezeService extends AccountFreezeApi {

    public String freeze(String tenantId, String mchNo, long amountFen, String refNo);
    /** V105（§10.1）：显式指定冻结到期时刻；到期由 T-FREEZE-EXPIRE 巡检解冻。 */
    public String freeze(String tenantId, String mchNo, long amountFen, String refNo, java.time.LocalDateTime expiresAt);
    public String release(String tenantId, String mchNo, long amountFen, String refNo);
    public String settle(String tenantId, String mchNo, long amountFen, String refNo);
    public String inTransit(String tenantId, String mchNo, long amountFen, String refNo);
    public String payoutFromFrozen(String tenantId, String mchNo, long amountFen, String refNo);
    public String settleInTransit(String tenantId, String mchNo, long amountFen, String refNo);
    public String releaseInTransit(String tenantId, String mchNo, long amountFen, String refNo);
}
