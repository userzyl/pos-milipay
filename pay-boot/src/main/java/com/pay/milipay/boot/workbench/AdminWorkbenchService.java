package com.pay.milipay.boot.workbench;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 运营端工作台聚合（/v1/admin/workbench）。
 *
 * <p>数据全部来自真实库表：`pay_order`（今日成交、在途、成功率、分时趋势、渠道分布）、
 * `settle_order`（待结算）、`recon_diff`（对账差异）、`applyment`（待审核进件）、
 * `approval_order`（待审批）、`source` / `sp_profile` / `mch_app` / `source_credential`
 * （九节点健康度）。每条 SQL 独立 try/catch：单表缺失或异常只让对应指标降级为 0，
 * 不让整个工作台 500。</p>
 *
 * <p>口径与前端契约（`apps/op/src/api/workbench.ts`）保持一致：
 * 成交 = SUCCESS / PARTIAL_REFUNDED / REFUNDED；在途 = PAYING / UNKNOWN；
 * 成功率分母包含未知态（防止把未知洗成成功）。</p>
 */
@Service
public class AdminWorkbenchService {

    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:00");

    private final JdbcTemplate jdbc;

    public AdminWorkbenchService(ObjectProvider<JdbcTemplate> jdbcProvider) {
        this.jdbc = jdbcProvider.getIfAvailable();
    }

    public Map<String, Object> snapshot() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime todayStart = now.toLocalDate().atStartOfDay();
        LocalDateTime tomorrowStart = todayStart.plusDays(1);
        LocalDateTime trendStart = now.truncatedTo(java.time.temporal.ChronoUnit.HOURS).minusHours(7);

        // 今日按状态 + 渠道聚合
        List<Map<String, Object>> byStatusChannel = query(
                "SELECT status, channel_code, COUNT(*) cnt, COALESCE(SUM(amount),0) amt "
                        + "FROM pay_order WHERE created_at >= ? AND created_at < ? "
                        + "GROUP BY status, channel_code",
                ps -> { ps.setTimestamp(1, Timestamp.valueOf(todayStart)); ps.setTimestamp(2, Timestamp.valueOf(tomorrowStart)); });

        long paidFen = 0, paidCount = 0, transitFen = 0, transitCount = 0, unknownCount = 0;
        long totalOrders = 0;
        Map<String, long[]> channelAgg = new LinkedHashMap<>();
        for (Map<String, Object> row : byStatusChannel) {
            String status = str(row.get("status"));
            String channel = str(row.get("channel_code"));
            long cnt = num(row.get("cnt"));
            long amt = num(row.get("amt"));
            totalOrders += cnt;
            if (isSuccess(status)) {
                paidFen += amt;
                paidCount += cnt;
            }
            if ("PAYING".equals(status) || "UNKNOWN".equals(status)) {
                transitFen += amt;
                transitCount += cnt;
            }
            if ("UNKNOWN".equals(status)) {
                unknownCount += cnt;
            }
            long[] bucket = channelAgg.computeIfAbsent(channel, k -> new long[2]);
            if (isSuccess(status)) {
                bucket[0] += cnt;
                bucket[1] += amt;
            } else if ("PAYING".equals(status) || "UNKNOWN".equals(status)) {
                bucket[0] += 0;
            }
        }
        // 今日渠道分布（成功笔数）
        Map<String, long[]> channelSuccess = new LinkedHashMap<>();
        Map<String, Long> channelUnknown = new LinkedHashMap<>();
        for (Map<String, Object> row : byStatusChannel) {
            String status = str(row.get("status"));
            String channel = str(row.get("channel_code"));
            long[] bucket = channelSuccess.computeIfAbsent(channel, k -> new long[2]);
            if (isSuccess(status)) {
                bucket[0] += num(row.get("cnt"));
                bucket[1] += num(row.get("amt"));
            } else if ("UNKNOWN".equals(status) || "PAYING".equals(status)) {
                channelUnknown.merge(channel, num(row.get("cnt")), Long::sum);
            }
        }
        Map<String, String> channelNames = channelNames();

        // 待结算
        long pendingSettleFen = scalarLong(
                "SELECT COALESCE(SUM(net),0) FROM settle_order WHERE status IN ('CALCULATED','CONFIRMED')");
        long pendingSettleCount = scalarLong(
                "SELECT COUNT(*) FROM settle_order WHERE status = 'CALCULATED'");
        long reconPending = scalarLong("SELECT COUNT(*) FROM recon_diff WHERE status = 'PENDING'");
        long pendingApply = scalarLong(
                "SELECT COUNT(*) FROM applyment WHERE status IN ('PENDING','SUBMITTED','REVIEWING')");
        long pendingApprovals = scalarLong(
                "SELECT COUNT(*) FROM approval_order WHERE status IN ('PENDING','APPROVED_PENDING_EXEC')");

        // 分时趋势（最近 8 个小时桶）
        List<Map<String, Object>> hourlyRows = query(
                "SELECT DATE_FORMAT(created_at,'%Y-%m-%d %H:00:00') hr, status, "
                        + "COALESCE(SUM(amount),0) amt, COUNT(*) cnt FROM pay_order "
                        + "WHERE created_at >= ? GROUP BY hr, status",
                ps -> ps.setTimestamp(1, Timestamp.valueOf(trendStart)));
        Map<String, long[]> hourly = new LinkedHashMap<>();
        for (int i = 0; i < 8; i++) {
            LocalDateTime h = trendStart.plusHours(i);
            hourly.put(h.format(MINUTE), new long[2]);
        }
        for (Map<String, Object> row : hourlyRows) {
            String hr = str(row.get("hr"));
            long[] bucket = hourly.get(hr);
            if (bucket != null && isSuccess(str(row.get("status")))) {
                bucket[0] += num(row.get("amt"));
                bucket[1] += num(row.get("cnt"));
            }
        }
        List<Map<String, Object>> trendPoints = new ArrayList<>();
        for (Map.Entry<String, long[]> entry : hourly.entrySet()) {
            LocalDateTime at = LocalDateTime.parse(entry.getKey(), MINUTE);
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("label", at.format(HOUR));
            point.put("display", formatFen(entry.getValue()[0]));
            point.put("value", entry.getValue()[0]);
            trendPoints.add(point);
        }

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("generated_at", now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));

        String rate = totalOrders == 0
                ? "—"
                : String.format("%.1f%%", (paidCount * 100.0) / totalOrders);

        snapshot.put("kpi", List.of(
                kpi("today_amount", "今日交易额", formatFen(paidFen), "元",
                        "成功 " + paidCount + " 笔，占今日 " + totalOrders + " 笔下单", "neutral"),
                kpi("success_count", "成功笔数", String.valueOf(paidCount), "笔",
                        "今日累计下单 " + totalOrders + " 笔", "up"),
                kpi("pending_settle", "待结算", formatFen(pendingSettleFen), "元",
                        pendingSettleCount + " 张待处理", "warn"),
                kpi("in_transit", "在途", formatFen(transitFen), "元",
                        transitCount + " 笔已受理未收敛，需查单", "warn")
        ));

        snapshot.put("chain", buildChain(
                totalOrders, unknownCount, pendingApply, reconPending, paidFen > 0 || totalOrders > 0));
        snapshot.put("todos", buildTodos(
                pendingApply, pendingApprovals, pendingSettleCount, unknownCount, transitCount));
        snapshot.put("exceptions", buildExceptions());
        snapshot.put("channel_split", buildChannelSplit(channelSuccess, channelUnknown, channelNames));

        Map<String, Object> trend = new LinkedHashMap<>();
        trend.put("title", "今日交易趋势（分时）");
        trend.put("metric", "交易额（元）");
        trend.put("points", trendPoints);
        snapshot.put("trend", trend);

        Map<String, Object> success = new LinkedHashMap<>();
        success.put("rate", rate);
        success.put("success", paidCount);
        success.put("total", totalOrders);
        success.put("unknown", unknownCount);
        success.put("hint", "分母含处理中与未知态：只看成功/失败会把未知态洗成成功。");
        snapshot.put("success", success);
        return snapshot;
    }

    private boolean isSuccess(String status) {
        return "SUCCESS".equals(status) || "PARTIAL_REFUNDED".equals(status) || "REFUNDED".equals(status);
    }

    private List<Map<String, Object>> buildChannelSplit(Map<String, long[]> agg,
                                                        Map<String, Long> unknown,
                                                        Map<String, String> names) {
        List<Map<String, Object>> list = new ArrayList<>();
        List<Map.Entry<String, long[]>> entries = new ArrayList<>(agg.entrySet());
        entries.removeIf(e -> e.getValue()[0] <= 0 && unknown.getOrDefault(e.getKey(), 0L) <= 0);
        entries.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        for (Map.Entry<String, long[]> e : entries) {
            if (e.getValue()[0] <= 0) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("channel_code", e.getKey());
            item.put("channel_name", names.getOrDefault(e.getKey(), e.getKey()));
            item.put("count", e.getValue()[0]);
            item.put("amount_display", formatFen(e.getValue()[1]));
            item.put("unknown_count", unknown.getOrDefault(e.getKey(), 0L));
            list.add(item);
        }
        return list;
    }

    private List<Map<String, Object>> buildChain(long todayOrders, long unknownCount, long pendingApply,
                                                 long reconPending, boolean hasTraffic) {
        long spCount = scalarLong("SELECT COUNT(*) FROM sp_profile");
        long effectiveSources = scalarLong("SELECT COUNT(*) FROM source WHERE status = 'EFFECTIVE'");
        long totalSources = scalarLong("SELECT COUNT(*) FROM source");
        long appCount = scalarLong("SELECT COUNT(*) FROM mch_app");
        long settleCount = scalarLong("SELECT COUNT(*) FROM settle_order WHERE status IN ('CALCULATED','CONFIRMED')");
        long credCount = scalarLong("SELECT COUNT(*) FROM source_credential WHERE status = 'ACTIVE'");

        List<Map<String, Object>> nodes = new ArrayList<>();
        nodes.add(node(1, "租户开通", spCount == 0 ? "alert" : "healthy",
                spCount + " 家主体", "服务商与直连商户主体建档情况", "/admin/saas/tenants", "租户生命周期"));
        nodes.add(node(2, "渠道号源", effectiveSources == 0 ? "alert" : (effectiveSources < totalSources / 2 ? "alert" : "healthy"),
                effectiveSources + " / " + totalSources + " 个号源在线", "号源在线数与额度预警", "/admin/channel/sources", "号源列表"));
        nodes.add(node(3, "商户进件", pendingApply > 0 ? "alert" : "healthy",
                pendingApply + " 份待审核", "渠道进件与资料审核进度", "/admin/mch", "商户管理"));
        nodes.add(node(4, "应用密钥", appCount == 0 ? "alert" : "healthy",
                appCount + " 个应用", "商户应用密钥与回调配置", "/admin/open/apps", "开放应用"));
        nodes.add(node(5, "下单路由", hasTraffic ? "healthy" : "alert",
                todayOrders + " 笔今日下单", "路由规则与号源选择结果", "/admin/route/rules", "路由规则"));
        nodes.add(node(6, "渠道回调", unknownCount > 0 ? "error" : "healthy",
                unknownCount + " 笔未知态", "渠道回调与查单收敛情况", "/admin/trade/orders", "交易流水"));
        nodes.add(node(7, "对账差错", reconPending > 0 ? "alert" : "healthy",
                reconPending + " 条待处置", "对账差异池与 24 小时终态", "/admin/finance/recon", "对账与差异"));
        nodes.add(node(8, "结算分润", "healthy",
                settleCount + " 张待结算", "结算单生成、复核与划付", "/admin/finance/settlements", "结算单"));
        nodes.add(node(9, "通知凭证", credCount == 0 ? "alert" : "healthy",
                credCount + " 套在用凭证", "号源凭证有效期与到期预警", "/admin/channel/credentials", "凭证台账"));
        return nodes;
    }

    private List<Map<String, Object>> buildTodos(long pendingApply, long pendingApprovals,
                                                 long pendingSettle, long unknownCount, long transitCount) {
        List<Map<String, Object>> todos = new ArrayList<>();
        todos.add(todo("mch-apply", "商户进件待审核", pendingApply, "merchant.profile.read",
                "/admin/mch", "审核只受理资料，不改变渠道侧报备状态"));
        todos.add(todo("settle-confirm", "结算单待确认", pendingSettle, "finance.settlement.read",
                "/admin/finance/settlements", "仅「已计算」可确认，确认后进入划付"));
        todos.add(todo("in-transit", "在途与处理中待收敛", transitCount, "trade.order.page",
                "/admin/trade/orders", "处理中不是失败：只能查单，不得重试支付"));
        todos.add(todo("approval", "审批单待处理", pendingApprovals, "gov.approval.read",
                "/admin/govern", "审批通过 ≠ 已执行，需再走一次执行步骤"));
        todos.add(todo("unknown", "未知态待查单", unknownCount, "trade.order.page",
                "/admin/trade/orders", "未知状态绝不判成功也不判失败，满 24 小时才落已忽略"));
        return todos;
    }

    private List<Map<String, Object>> buildExceptions() {
        List<Map<String, Object>> list = new ArrayList<>();
        List<Map<String, Object>> unknownOrders = query(
                "SELECT pay_no, status, amount, created_at, channel_code FROM pay_order "
                        + "WHERE status IN ('UNKNOWN','PAYING') ORDER BY created_at DESC LIMIT 5",
                null);
        for (Map<String, Object> row : unknownOrders) {
            String status = str(row.get("status"));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("no", str(row.get("pay_no")));
            item.put("kind", "payment");
            item.put("status_code", status);
            item.put("state", "UNKNOWN".equals(status) ? "unknown" : "pending");
            item.put("title", "渠道：" + str(row.get("channel_code")) + " · 待查单收敛");
            item.put("amount_display", formatFen(num(row.get("amount"))));
            item.put("occurred_at", formatTime(row.get("created_at")));
            item.put("owner", "运营值班");
            item.put("path", "/admin/trade/orders");
            list.add(item);
        }
        List<Map<String, Object>> diffs = query(
                "SELECT diff_no, diff_type, delta, deadline_at FROM recon_diff WHERE status = 'PENDING' "
                        + "ORDER BY created_at DESC LIMIT 5", null);
        for (Map<String, Object> row : diffs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("no", str(row.get("diff_no")));
            item.put("kind", "reconDiff");
            item.put("status_code", "PENDING");
            item.put("state", "pending");
            item.put("title", "对账差异 · " + str(row.get("diff_type")));
            item.put("amount_display", formatFen(num(row.get("delta"))));
            item.put("occurred_at", formatTime(row.get("deadline_at")));
            item.put("owner", "平台财务");
            item.put("path", "/admin/finance/recon");
            list.add(item);
        }
        return list;
    }

    private Map<String, String> channelNames() {
        Map<String, String> map = new LinkedHashMap<>();
        for (Map<String, Object> row : query("SELECT channel_code, channel_name FROM channel", null)) {
            map.put(str(row.get("channel_code")), str(row.get("channel_name")));
        }
        return map;
    }

    private Map<String, Object> kpi(String key, String label, String value, String unit, String hint, String tone) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("label", label);
        m.put("value", value);
        m.put("unit", unit);
        m.put("hint", hint);
        m.put("tone", tone);
        return m;
    }

    private Map<String, Object> node(int no, String name, String state, String metric,
                                     String detail, String path, String label) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("node_no", no);
        m.put("name", name);
        m.put("state", state);
        m.put("metric", metric);
        m.put("detail", detail);
        m.put("target_path", path);
        m.put("target_label", label);
        return m;
    }

    private Map<String, Object> todo(String key, String label, long count, String permission,
                                     String path, String hint) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("label", label);
        m.put("count", count);
        m.put("permission", permission);
        m.put("path", path);
        m.put("hint", hint);
        return m;
    }

    /** 查询并吞掉单表异常：返回空列表而不是让整个工作台失败。 */
    private List<Map<String, Object>> query(String sql, org.springframework.jdbc.core.PreparedStatementSetter setter) {
        if (jdbc == null) return List.of();
        try {
            return setter == null ? jdbc.queryForList(sql) : jdbc.queryForList(sql, setter);
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private long scalarLong(String sql) {
        if (jdbc == null) return 0L;
        try {
            Long v = jdbc.queryForObject(sql, Long.class);
            return v == null ? 0L : v;
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static long num(Object v) {
        if (v instanceof Number n) return n.longValue();
        if (v == null) return 0L;
        try {
            return new BigDecimal(String.valueOf(v)).longValue();
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static String formatFen(long fen) {
        DecimalFormat df = new DecimalFormat("#,##0.00");
        return df.format(BigDecimal.valueOf(fen).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP));
    }

    private static String formatTime(Object v) {
        if (v instanceof Timestamp ts) return ts.toLocalDateTime().format(MINUTE);
        if (v instanceof LocalDateTime ldt) return ldt.format(MINUTE);
        return str(v);
    }
}
