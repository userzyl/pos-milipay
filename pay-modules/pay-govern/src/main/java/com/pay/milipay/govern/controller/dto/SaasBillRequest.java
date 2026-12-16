package com.pay.milipay.govern.controller.dto;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.repository.model.ConfigItemPO;
import com.pay.milipay.govern.repository.model.SaasEntitlementPO;
import com.pay.milipay.govern.repository.model.SaasPlanPO;
import com.pay.milipay.govern.service.GovernQueryService;
import com.pay.milipay.govern.service.TicketAlertService;
import com.pay.milipay.govern.service.SaasService;
import com.pay.milipay.govern.repository.model.SaasBillPO;
import com.pay.milipay.govern.repository.model.SaasBillAdjustPO;
import com.pay.milipay.govern.repository.model.SaasSubscriptionPO;
import com.pay.milipay.govern.repository.model.SaasUsagePO;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.repository.model.TicketPO;
import com.pay.milipay.govern.repository.model.AlertRecordPO;
import com.pay.milipay.isolation.context.DataScope;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * F11：账单金额由服务端按套餐月价计算，请求体不再接受 amount。
 */
public record SaasBillRequest(String tenantId, String period, String planNo,
                              Long discount, String adjustNo, java.time.LocalDateTime dueAt) {
}
