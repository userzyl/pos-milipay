package com.pay.milipay.isolation.sql;

import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.context.TenantPrincipal;
import com.pay.milipay.isolation.table.TableClass;
import com.pay.milipay.isolation.table.TableRegistry;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 租户 SQL 谓词校验（闸四）。缺谓词或未登记表一律拒绝，不自动补全。
 *
 * <p>这是轻量文本校验，不是 SQL 解析器；边界以单测覆盖。业务代码禁止手写 JDBC 绕过。</p>
 */
public final class TenantSqlGuard {

    public enum StatementKind {
        SELECT, INSERT, UPDATE, DELETE, OTHER
    }

    public record CheckResult(Set<String> tables, boolean platformScoped) {
    }

    private static final Pattern TABLE_PATTERN = Pattern.compile(
            "\\b(?:from|join|update|into)\\s+[`\"]?([a-z][a-z0-9_]*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TENANT_PREDICATE = Pattern.compile(
            "\\btenant_id\\s*(?:=|in\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern OWNER_PREDICATE = Pattern.compile(
            "\\bowner_tenant_id\\s*(?:=|in\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SP_PREDICATE = Pattern.compile(
            "\\bsp_no\\s*(?:=|in\\b)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRECT_SP_PREDICATE = Pattern.compile(
            "\\bsp_no\\s*=\\s*'?0'?", Pattern.CASE_INSENSITIVE);

    private static final Set<String> APPEND_ONLY = Set.of(
            "pay_order_trace", "refund_order_trace", "account_flow", "entry", "route_decision_log",
            "op_log", "access_log", "login_log", "act_as_log", "view_as_log", "callback_record");

    /**
     * 闸四：校验 SQL 是否带租户/归属谓词。缺谓词、未登记表、租户访问 C 类、租户写 B/F 类、
     * 轨迹表 UPDATE/DELETE 一律拒绝；只校验不补全，避免线上静默带条件掩盖缺陷。
     */
    public CheckResult check(String sql, TenantPrincipal principal) {
        if (sql == null || sql.isBlank()) {
            throw new IsolationViolationException("empty SQL is not allowed");
        }
        String lower = sql.toLowerCase(Locale.ROOT);
        StatementKind kind = kindOf(lower);
        if (kind == StatementKind.OTHER) {
            throw new IsolationViolationException("unsupported statement kind");
        }
        Set<String> tables = extractTables(sql);
        boolean platformScoped = false;

        for (String table : tables) {
            TableClass tableClass;
            try {
                tableClass = TableRegistry.require(table);
            } catch (IllegalStateException e) {
                throw new IsolationViolationException(e.getMessage());
            }
            if (tableClass == TableClass.PLATFORM_OPS && (principal == null || principal.scope() != DataScope.PLATFORM)) {
                throw new IsolationViolationException("platform-only table: " + table);
            }
            if ((tableClass == TableClass.SHARED_READONLY || tableClass == TableClass.GLOBAL_FACT)
                    && kind != StatementKind.SELECT
                    && (principal == null || principal.scope() != DataScope.PLATFORM)) {
                throw new IsolationViolationException("tenant write to shared table: " + table);
            }
            if (APPEND_ONLY.contains(table) && (kind == StatementKind.UPDATE || kind == StatementKind.DELETE)) {
                throw new IsolationViolationException("append-only table: " + table);
            }
            if (tableClass.requiresTenantColumn()) {
                if (principal == null) {
                    throw new IsolationViolationException("70300004");
                }
                if (principal.scope() == DataScope.PLATFORM) {
                    platformScoped = true;
                    continue;
                }
                verifyPredicate(table, tableClass, kind, lower, principal);
            }
        }
        return new CheckResult(tables, platformScoped);
    }

    /**
     * 按数据域校验谓词形状：SERVICE_PROVIDER 必须同时有 tenant_id 与 sp_no；
     * DIRECT_MERCHANT 必须把 sp_no 钉为 '0'；E 类资源表只允许服务商按 owner_tenant_id 查。
     */
    private void verifyPredicate(String table, TableClass tableClass, StatementKind kind,
                                 String lower, TenantPrincipal principal) {
        String tenantColumn = tableClass.tenantColumn();
        if (kind == StatementKind.INSERT) {
            if (!insertColumnsContain(lower, table, tenantColumn)) {
                throw new IsolationViolationException("insert without " + tenantColumn + ": " + table);
            }
            return;
        }
        if (tableClass == TableClass.RESOURCE_OWNED) {
            if (principal.scope() != DataScope.SERVICE_PROVIDER) {
                throw new IsolationViolationException("resource tables are service-provider scoped: " + table);
            }
            if (!OWNER_PREDICATE.matcher(lower).find()) {
                throw new IsolationViolationException("missing owner_tenant_id predicate: " + table);
            }
            return;
        }
        if (!TENANT_PREDICATE.matcher(lower).find()) {
            throw new IsolationViolationException("missing " + tenantColumn + " predicate: " + table);
        }
        if (principal.scope() == DataScope.SERVICE_PROVIDER) {
            if (!SP_PREDICATE.matcher(lower).find()) {
                throw new IsolationViolationException("service-provider query must include sp_no: " + table);
            }
        } else if (principal.scope() == DataScope.DIRECT_MERCHANT) {
            if (!DIRECT_SP_PREDICATE.matcher(lower).find()) {
                throw new IsolationViolationException("direct-merchant query must pin sp_no='0': " + table);
            }
        }
    }

    private boolean insertColumnsContain(String lower, String table, String tenantColumn) {
        Pattern pattern = Pattern.compile(
                "insert\\s+into\\s+[`\"]?" + Pattern.quote(table) + "[`\"]?\\s*\\(([^)]*)\\)",
                Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(lower);
        if (!matcher.find()) {
            return false;
        }
        String columns = matcher.group(1);
        return Pattern.compile("\\b" + Pattern.quote(tenantColumn) + "\\b").matcher(columns).find();
    }

    private Set<String> extractTables(String sql) {
        Set<String> tables = new LinkedHashSet<>();
        Matcher matcher = TABLE_PATTERN.matcher(sql);
        while (matcher.find()) {
            tables.add(matcher.group(1).toLowerCase(Locale.ROOT));
        }
        return tables;
    }

    private StatementKind kindOf(String lower) {
        String trimmed = lower.stripLeading();
        if (trimmed.startsWith("select") || trimmed.startsWith("with")) {
            return StatementKind.SELECT;
        }
        if (trimmed.startsWith("insert")) {
            return StatementKind.INSERT;
        }
        if (trimmed.startsWith("update")) {
            return StatementKind.UPDATE;
        }
        if (trimmed.startsWith("delete")) {
            return StatementKind.DELETE;
        }
        return StatementKind.OTHER;
    }
}
