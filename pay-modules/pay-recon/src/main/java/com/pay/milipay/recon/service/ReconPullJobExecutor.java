package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.contracts.recon.ReconBillApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.recon.repository.model.ReconFilePO;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * S08 / T-11：拉取对账单并完成首轮对账（拉取 → 解析 → 比对一条链路）。
 *
 * <p>账单经 {@link ReconBillApi} 桥接（号源凭证装配在 trade 侧完成），解析沿用
 * {@link ReconFileService}（CSV：pay_no,amount,fee,status[,tenant_id,mch_no]，按 file_hash 幂等）；
 * 平台侧行经 {@link TradeQueryApi#reconLines} 导出，随后交给既有对账服务落批次/明细/差异。
 * 任一步不可用（无账单接口/无平台行）计入失败并给出明确原因，不伪造成功。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconPullJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ReconPullJobExecutor.class);

    private final ObjectProvider<ReconBillApi> billApiProvider;
    private final ObjectProvider<TradeQueryApi> tradeApiProvider;
    private final ReconFileService fileService;
    private final ReconService reconService;

    @Value("${pay.recon.bill-channels:WXPAY,ALIPAY}")
    private String billChannels = "WXPAY,ALIPAY";

    public ReconPullJobExecutor(ObjectProvider<ReconBillApi> billApiProvider,
                                ObjectProvider<TradeQueryApi> tradeApiProvider,
                                ReconFileService fileService, ReconService reconService) {
        this.billApiProvider = billApiProvider;
        this.tradeApiProvider = tradeApiProvider;
        this.fileService = fileService;
        this.reconService = reconService;
    }

    @Override
    public String jobCode() {
        return "T-11";
    }

    @Override
    public Result execute(Integer shardNo) {
        ReconBillApi billApi = billApiProvider == null ? null : billApiProvider.getIfAvailable();
        TradeQueryApi tradeApi = tradeApiProvider == null ? null : tradeApiProvider.getIfAvailable();
        if (billApi == null || tradeApi == null) {
            return new Result(false, 0, 0,
                    "BILL_OR_TRADE_API_NOT_WIRED: 账单桥接/交易导出契约未装配");
        }
        LocalDate settleDate = LocalDate.now().minusDays(1);
        int total = 0;
        int fail = 0;
        List<String> notes = new ArrayList<>();
        for (String channel : channels()) {
            try {
                Optional<ReconBillApi.Bill> bill = billApi.fetchDailyBill(channel, settleDate, "SYSTEM");
                if (bill.isEmpty()) {
                    fail++;
                    notes.add(channel + ":NO_BILL");
                    continue;
                }
                ReconFileService.ParseResult parsed = fileService.registerAndParse(channel, settleDate,
                        bill.get().fileName(), bill.get().content());
                if (parsed.lines().isEmpty()) {
                    total++;
                    notes.add(channel + ":DUPLICATE_OR_EMPTY_FILE");
                    continue;
                }
                List<TradeQueryApi.ReconLine> platform = tradeApi.reconLines(settleDate, channel);
                if (platform == null || platform.isEmpty()) {
                    fail++;
                    notes.add(channel + ":NO_PLATFORM_LINES");
                    continue;
                }
                List<ReconService.Line> channelLines = parsed.lines();
                ReconFilePO file = parsed.file();
                var batch = reconService.start(new ReconService.StartCommand(channel, settleDate, 1,
                        file == null ? null : file.fileNo, "SYSTEM"));
                reconService.reconcile(new ReconService.ReconcileCommand(batch.batchNo,
                        toPlatformLines(platform), channelLines));
                total++;
                notes.add(channel + ":RECONCILED");
            } catch (RuntimeException e) {
                fail++;
                notes.add(channel + ":" + e.getClass().getSimpleName() + ":" + safeMsg(e));
                log.warn("recon pull failed channel={} err={}", channel, e.getMessage());
            }
        }
        return new Result(fail == 0, total, fail, String.join(";", notes));
    }

    private List<String> channels() {
        if (billChannels == null || billChannels.isBlank()) {
            return List.of();
        }
        List<String> list = new ArrayList<>();
        for (String c : billChannels.split(",")) {
            if (c != null && !c.isBlank()) {
                list.add(c.trim().toUpperCase(java.util.Locale.ROOT));
            }
        }
        return list;
    }

    private static List<ReconService.Line> toPlatformLines(List<TradeQueryApi.ReconLine> rows) {
        List<ReconService.Line> lines = new ArrayList<>();
        for (TradeQueryApi.ReconLine r : rows) {
            lines.add(new ReconService.Line(r.tenantId(), r.mchNo(), r.payNo(),
                    r.channelTradeNo(), r.amount(), r.fee(), r.status(), r.outTradeNo()));
        }
        return lines;
    }

    private static String safeMsg(RuntimeException e) {
        String m = e.getMessage();
        return m == null ? "" : (m.length() > 80 ? m.substring(0, 80) : m);
    }
}
