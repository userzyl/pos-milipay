package com.pay.milipay.risk.service;

import com.pay.milipay.risk.repository.model.RiskListPO;
import java.time.LocalDateTime;
import java.util.List;

public interface RiskListService {

    /** 登记命令；objectValue 为明文，只在服务内部摘要后丢弃。 */
    public record AddListCommand(String listType, String objectType, String objectValue,
                                 String objectMask, String scope, String tenantId, String source,
                                 LocalDateTime effectiveFrom, LocalDateTime expireAt) {
    }
    public RiskListPO add(AddListCommand command);
    public void remove(String listNo);
    public List<RiskListPO> list(String listType, String tenantId);
}
