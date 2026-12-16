package com.pay.milipay.settle.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.settle.mapper.SettleDerivationMapper;
import com.pay.milipay.settle.service.SettleDerivationService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * FIN-02 / F05：按 entry 的 biz_type + account_code 派生结算五项，支持按商户 + 日账期。
 *
 * <p>口径：gross=PAY_IN 借 1101；fee=PAY_IN 贷 4001；refund=REFUND_OUT 借 2001；
 * split=SPLIT 借 2002；penalty=ADJUST 贷 4002。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleDerivationServiceImpl implements SettleDerivationService {

    private final SettleDerivationMapper mapper;

    public SettleDerivationServiceImpl(SettleDerivationMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Derived derive(String tenantId, String mchNo, String period) {
        Window window = windowOf(tenantId, period);
        Map<String, long[]> sums = new HashMap<>();
        List<Map<String, Object>> rows = isBlank(mchNo)
                ? mapper.sumByBizType(tenantId, window.start(), window.end())
                : mapper.sumByBizTypeMch(tenantId, mchNo, window.start(), window.end());
        for (Map<String, Object> row : rows) {
            String bizType = String.valueOf(row.get("bizType"));
            String accountCode = String.valueOf(row.get("accountCode"));
            long debit = number(row.get("debitSum"));
            long credit = number(row.get("creditSum"));
            sums.put(key(bizType, accountCode), new long[]{debit, credit});
        }
        long gross = debit(sums, "PAY_IN", "1101");
        long fee = credit(sums, "PAY_IN", "4001");
        long refund = debit(sums, "REFUND_OUT", "2001");
        long split = debit(sums, "SPLIT", "2002");
        long penalty = credit(sums, "ADJUST", "4002");
        return new Derived(gross, fee, refund, split, penalty);
    }

    @Override
    public LocalDate lastTradeDate(String tenantId, String mchNo, String period) {
        Window window = windowOf(tenantId, period);
        LocalDate last = isBlank(mchNo)
                ? mapper.lastTradeDate(tenantId, window.start(), window.end())
                : mapper.lastTradeDateMch(tenantId, mchNo, window.start(), window.end());
        if (last == null) {
            // 时点必须来自真实交易；账期内没有交易就没有 D，不能默认今天
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "账期内无交易记录，不能生成结算单");
        }
        return last;
    }

    @Override
    public List<Map<String, Object>> unassigned(String tenantId, String period) {
        Window window = windowOf(tenantId, period);
        return mapper.selectUnassigned(tenantId, window.start(), window.end());
    }

    /** yyyyMM（整月）或 yyyyMMdd（单日）→ [start, end)。 */
    private static Window windowOf(String tenantId, String period) {
        if (tenantId == null || tenantId.isBlank() || period == null || period.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "结算派生缺少租户或账期");
        }
        try {
            if (period.length() == 8) {
                LocalDate day = LocalDate.parse(period,
                        java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
                return new Window(day.atStartOfDay(), day.plusDays(1).atStartOfDay());
            }
            if (period.length() == 6) {
                YearMonth month = YearMonth.parse(period,
                        java.time.format.DateTimeFormatter.ofPattern("yyyyMM"));
                return new Window(month.atDay(1).atStartOfDay(),
                        month.plusMonths(1).atDay(1).atStartOfDay());
            }
        } catch (RuntimeException e) {
            // fallthrough → 统一报格式错误
        }
        throw new BizException(CommonErrorCode.PARAM_MISSING,
                "账期格式必须为 yyyyMM 或 yyyyMMdd: " + period);
    }

    private record Window(LocalDateTime start, LocalDateTime end) {
    }

    private static String key(String bizType, String accountCode) {
        return bizType + "|" + accountCode;
    }

    private static long debit(Map<String, long[]> sums, String bizType, String accountCode) {
        long[] v = sums.get(key(bizType, accountCode));
        return v == null ? 0L : v[0];
    }

    private static long credit(Map<String, long[]> sums, String bizType, String accountCode) {
        long[] v = sums.get(key(bizType, accountCode));
        return v == null ? 0L : v[1];
    }

    private static long number(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        return value == null ? 0L : Long.parseLong(value.toString());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
