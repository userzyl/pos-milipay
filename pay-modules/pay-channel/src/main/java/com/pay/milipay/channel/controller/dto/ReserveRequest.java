package com.pay.milipay.channel.controller.dto;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.channel.repository.model.ChannelCapabilityPO;
import com.pay.milipay.channel.repository.model.ChannelMaintainWindowPO;
import com.pay.milipay.channel.repository.model.ChannelStatusMapPO;
import com.pay.milipay.channel.repository.model.CategoryPO;
import com.pay.milipay.channel.repository.model.CostVersionPO;
import com.pay.milipay.channel.repository.model.SourceAppidPO;
import com.pay.milipay.channel.repository.model.SourceCapacityPO;
import com.pay.milipay.channel.repository.model.SourceHealthPO;
import com.pay.milipay.channel.repository.model.SourceScenePO;
import com.pay.milipay.channel.service.CapacityReservationService;
import com.pay.milipay.channel.service.ChannelAdminService;
import com.pay.milipay.channel.service.ChannelAdminService.ChannelView;
import com.pay.milipay.channel.service.ChannelAdminService.SourceView;
import com.pay.milipay.channel.service.ChannelConfigService;
import com.pay.milipay.channel.service.SourceTabService;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

public record ReserveRequest(String sourceNo, Long limitFen, Long amountFen, Long ttlSeconds) {
}
