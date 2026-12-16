package com.pay.milipay.risk.controller.dto;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.risk.repository.model.AmlReportPO;
import com.pay.milipay.risk.repository.model.DispositionRecordPO;
import com.pay.milipay.risk.repository.model.EvidencePackagePO;
import com.pay.milipay.risk.repository.model.JudicialAssistPO;
import com.pay.milipay.risk.repository.model.LegalHoldPO;
import com.pay.milipay.risk.repository.model.RiskInspectionPO;
import com.pay.milipay.risk.repository.model.RiskLevelPO;
import com.pay.milipay.risk.repository.model.RiskListPO;
import com.pay.milipay.risk.repository.model.RiskRulePO;
import com.pay.milipay.risk.service.AmlReportService;
import com.pay.milipay.risk.service.DispositionService;
import com.pay.milipay.risk.service.EvidencePackageService;
import com.pay.milipay.risk.service.JudicialAssistService;
import com.pay.milipay.risk.service.LegalHoldService;
import com.pay.milipay.risk.service.RiskInspectionService;
import com.pay.milipay.risk.service.RiskLevelService;
import com.pay.milipay.risk.service.RiskListService;
import com.pay.milipay.risk.service.RiskRuleAdminService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

public record JudicialExecuteRequest(String assistNo, String executor1, String executor2,
                                     String result, String recordRef) {
}
