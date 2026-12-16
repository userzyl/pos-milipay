package com.pay.milipay.recon.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.recon.controller.dto.ReconBatchVo;
import com.pay.milipay.recon.controller.dto.ReconDiffVo;
import com.pay.milipay.recon.controller.dto.ReconFileVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.recon.service.ReconFileService;
import com.pay.milipay.recon.service.ReconQueryService;
import com.pay.milipay.recon.service.ReconService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.recon.controller.dto.*;

/** 对账域管理查询与执行入口（P2-11 / P1-11）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconAdminController {

    private final ReconQueryService queryService;
    private final ReconService reconService;
    private final ReconFileService reconFileService;
    private final com.pay.milipay.recon.service.AdjustService adjustService;

    public ReconAdminController(ReconQueryService queryService, ReconService reconService,
                                ReconFileService reconFileService,
                                com.pay.milipay.recon.service.AdjustService adjustService) {
        this.queryService = queryService;
        this.reconService = reconService;
        this.reconFileService = reconFileService;
        this.adjustService = adjustService;
    }

    /** S08：调账建单（双人复核前）。 */
    @PostMapping("/v1/admin/recon/adjust")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_ADJUST_WRITE)
    public Result<AdjustOrderVo> createAdjust(
            @RequestBody AdjustCreateRequest request) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(AdjustOrderVo.of(adjustService.create(request.tenantId(), request.bizType(), request.refNo(),
                request.direction(), request.amount() == null ? 0L : request.amount(),
                request.reasonCode(), claims.accountId())));
    }

    /** S08：调账双人复核（复核人不得为建单人且两人不同）。 */
    @PostMapping("/v1/admin/recon/adjust/review")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_ADJUST_REVIEW)
    public Result<AdjustOrderVo> reviewAdjust(
            @RequestBody AdjustReviewRequest request) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        if (request == null || request.adjustNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(AdjustOrderVo.of(adjustService.review(request.adjustNo(), request.reviewer1(), request.reviewer2(),
                claims.accountId())));
    }

    /** S08：调账执行（必须已复核；凭证号由结算域回填后可查）。 */
    @PostMapping("/v1/admin/recon/adjust/execute")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_ADJUST_EXECUTE)
    public Result<AdjustOrderVo> executeAdjust(
            @RequestBody AdjustExecuteRequest request) {
        requirePlatform();
        if (request == null || request.adjustNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(AdjustOrderVo.of(adjustService.execute(request.adjustNo(), request.voucherNo())));
    }

    @GetMapping("/v1/admin/recon/batches")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_READ)
    public Result<List<ReconBatchVo>> batches() {
        requirePlatform();
        return Result.ok(ReconBatchVo.ofList(queryService.batches()), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/recon/diffs")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_DIFF_READ)
    public Result<List<ReconDiffVo>> diffs(
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return Result.ok(ReconDiffVo.ofList(queryService.diffs(status)), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/recon/files")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_FILE_READ)
    public Result<List<ReconFileVo>> files() {
        requirePlatform();
        return Result.ok(ReconFileVo.ofList(queryService.files()), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/recon/batches")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_BATCH_CREATE)
    public Result<ReconBatchVo> startBatch(@RequestBody StartBatchRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(ReconBatchVo.of(reconService.start(new ReconService.StartCommand(request.channelCode(),
                request.settleDate(), request.roundNo() == null ? 1 : request.roundNo(),
                request.fileRef(), "ADMIN"))));
    }

    @PostMapping("/v1/admin/recon/reconcile")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_RUN)
    public Result<ReconBatchVo> reconcile(@RequestBody ReconcileRequest request) {
        requirePlatform();
        if (request == null || request.batchNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(ReconBatchVo.of(reconService.reconcile(new ReconService.ReconcileCommand(request.batchNo(),
                toLines(request.platform()), toLines(request.channel())))));
    }

    @PostMapping("/v1/admin/recon/diffs/handle")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_DIFF_HANDLE)
    public Result<ReconDiffVo> handleDiff(@RequestBody ReconDiffHandleRequest request) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        if (request == null || request.diffNo() == null || request.action() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(ReconDiffVo.of(reconService.handle(new ReconService.HandleCommand(
                request.diffNo(), request.action(), request.reasonCode(), request.evidenceRef(),
                claims.accountId(), request.confirmationId(), request.holdExpectAt(),
                request.writeoffOwner(), request.ignoreReason(), request.manualTicketNo(),
                request.manualOwner()))));
    }

    /**
     * F01：差异处置前置。返回是否需复核；需要时返回确认单 id（由另一登录会话确认）。
     */
    @PostMapping("/v1/admin/recon/diff/{diffNo}/prepare")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_DIFF_PREPARE)
    public Result<ReconService.PrepareView> prepareDiff(@PathVariable("diffNo") String diffNo) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        return ok(reconService.prepare(new ReconService.PrepareCommand(diffNo, claims.accountId())));
    }

    @PostMapping("/v1/admin/recon/next-round")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_NEXT_ROUND)
    public Result<ReconBatchVo> nextRound(@RequestParam String batchNo) {
        requirePlatform();
        return ok(ReconBatchVo.of(reconService.nextRound(batchNo)));
    }

    /** §11.1 汇总级（按月）：按渠道 × 月聚合，回答“总数对不对”。 */
    @GetMapping("/v1/admin/recon/monthly-summary")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_READ)
    public Result<List<com.pay.milipay.recon.service.ReconService.MonthlySummary>> monthlySummary(
            @RequestParam("tenant_id") String tenantId,
            @RequestParam(name = "channel_code", required = false) String channelCode,
            @RequestParam("month") String month) {
        requirePlatform();
        java.time.YearMonth ym;
        try {
            ym = java.time.YearMonth.parse(month,
                    java.time.format.DateTimeFormatter.ofPattern("yyyyMM"));
        } catch (RuntimeException e) {
            throw new BizException(CommonErrorCode.PARAM_INVALID, "month 格式必须为 yyyyMM");
        }
        return ok(reconService.monthlySummary(tenantId, channelCode, ym));
    }

    /** §11.4 差异“已登记”出口：知道有这笔但暂时处理不了，属正常出口。 */
    @PostMapping("/v1/admin/recon/diffs/register")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_DIFF_HANDLE)
    public Result<ReconDiffVo> registerDiff(@RequestBody java.util.Map<String, Object> request) {
        requirePlatform();
        TokenClaims claims = SecurityContext.claims();
        if (request == null || request.get("diff_no") == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(ReconDiffVo.of(reconService.register(
                request.get("tenant_id") == null ? null : String.valueOf(request.get("tenant_id")),
                String.valueOf(request.get("diff_no")),
                request.get("reason_code") == null ? null : String.valueOf(request.get("reason_code")),
                claims.accountId())));
    }

    @PostMapping("/v1/admin/recon/auto-close")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_AUTO_CLOSE)
    public Result<Integer> autoClose() {
        requirePlatform();
        return ok(reconService.autoCloseExpired(java.time.LocalDateTime.now()));
    }

    @PostMapping("/v1/admin/recon/files/parse")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_FILE_PARSE)
    public Result<List<ReconFileService.ParseResult>> parseFile(@RequestBody ParseFileRequest request) {
        requirePlatform();
        if (request == null || request.channelCode() == null || request.settleDate() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(List.of(reconFileService.registerAndParse(request.channelCode(),
                request.settleDate(), request.fileName(), request.content())));
    }

    private static List<ReconService.Line> toLines(List<LineRequest> rows) {
        if (rows == null) {
            return List.of();
        }
        return rows.stream().map(r -> new ReconService.Line(r.tenantId(), r.mchNo(), r.payNo(),
                r.channelTradeNo(), r.amount() == null ? 0 : r.amount(),
                r.fee() == null ? 0 : r.fee(), r.status(), r.outTradeNo())).toList();
    }

    private <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }
}
