package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.govern.repository.AlertRecordRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.AlertRecordPO;
import com.pay.milipay.govern.service.TicketAlertService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** {@link AlertApi} 实现：复用 {@link TicketAlertService} 的编号与落库口径。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AlertApiImpl implements AlertApi {

    private final TicketAlertService ticketAlertService;
    private final AlertRecordRepository alertMapper;

    public AlertApiImpl(TicketAlertService ticketAlertService, AlertRecordRepository alertMapper) {
        this.ticketAlertService = ticketAlertService;
        this.alertMapper = alertMapper;
    }

    @Override
    public Alert raise(String level, String ruleCode, String objectRef) {
        AlertRecordPO po = ticketAlertService.raiseAlert(level, ruleCode, objectRef);
        return new Alert(po.alertNo, po.level, po.ruleCode, po.objectRef);
    }

    @Override
    public boolean existsOpen(String ruleCode, String objectRef) {
        Long count = alertMapper.selectCount(new Query<AlertRecordPO>()
                .eq("rule_code", ruleCode)
                .eq("object_ref", objectRef)
                .isNull("resolved_at"));
        return count != null && count > 0;
    }
}
