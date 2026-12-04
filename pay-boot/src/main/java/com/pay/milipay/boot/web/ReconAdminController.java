package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.recon.entity.ReconBatchPO;
import com.pay.milipay.recon.entity.ReconDiffPO;
import com.pay.milipay.recon.entity.ReconFilePO;
import com.pay.milipay.recon.service.ReconQueryService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 对账域管理查询（P2-11）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconAdminController {

    private final ReconQueryService queryService;

    public ReconAdminController(ReconQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/v1/admin/recon/batches")
    public Result<List<ReconBatchPO>> batches() {
        requirePlatform();
        return Result.ok(queryService.batches(), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/recon/diffs")
    public Result<List<ReconDiffPO>> diffs(
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return Result.ok(queryService.diffs(status), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/recon/files")
    public Result<List<ReconFilePO>> files() {
        requirePlatform();
        return Result.ok(queryService.files(), TraceContext.requestId(), TraceContext.traceId());
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }
}
