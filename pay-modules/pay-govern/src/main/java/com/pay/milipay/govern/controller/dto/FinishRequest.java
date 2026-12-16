package com.pay.milipay.govern.controller.dto;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.govern.repository.model.JobRecordPO;
import com.pay.milipay.govern.domain.constant.JobRegistry;
import com.pay.milipay.govern.service.JobService;
import com.pay.milipay.govern.service.JobExecutionService;
import com.pay.milipay.isolation.context.DataScope;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

public record FinishRequest(String jobNo, String status, int total, int fail, int costMs) {
}
