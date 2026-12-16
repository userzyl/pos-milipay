package com.pay.milipay.route.controller.dto;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.route.repository.model.DegradeSwitchPO;
import com.pay.milipay.route.repository.model.RouteRulePO;
import com.pay.milipay.route.repository.model.RouteWeightPO;
import com.pay.milipay.route.service.RouteAdminService;
import com.pay.milipay.contracts.route.RouteApi;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

public record RuleOption(String ruleNo, String ruleName, String status, String version) {
}
