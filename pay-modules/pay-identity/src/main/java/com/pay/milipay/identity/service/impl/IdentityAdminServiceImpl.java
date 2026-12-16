package com.pay.milipay.identity.service.impl;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.identity.mapper.IdentityGovernanceMapper;
import com.pay.milipay.identity.repository.IdentityRepository;
import com.pay.milipay.identity.service.*;
import com.pay.milipay.identity.*;
import com.pay.milipay.identity.mapper.IdentityMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 平台治理账号/角色只读查询（P-OP-11）。 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class IdentityAdminServiceImpl implements IdentityAdminService {

    /** §3.12.2：业务列表时间范围单次最长 92 天。 */
    public static final int MAX_RANGE_DAYS = 92;
    /** §3.12.1：深分页阈值；超过必须用游标。 */
    public static final int DEEP_PAGE_LIMIT = 10000;
    /** §3.12.3：≤5000 行同步导出。 */
    public static final int EXPORT_SYNC_LIMIT = 5000;
    private static final DateTimeFormatter CURSOR_TIME = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final IdentityMapper mapper;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    private final IdentityGovernanceMapper governanceMapper;

    /** 导出审计契约（可选装配）；未装配时只在响应头说明，不伪造审计。 */
    @Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.ExportAuditApi> exportAuditProvider;

    @Autowired
    public IdentityAdminServiceImpl(IdentityMapper mapper,
                                    org.springframework.security.crypto.password.PasswordEncoder passwordEncoder,
                                    IdentityGovernanceMapper governanceMapper) {
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
        this.governanceMapper = governanceMapper;
    }

    /** 兼容旧装配（单测只注入登录 mapper）。 */
    public IdentityAdminServiceImpl(IdentityMapper mapper,
                                    org.springframework.security.crypto.password.PasswordEncoder passwordEncoder) {
        this(mapper, passwordEncoder, null);
    }

    public PageResult<Map<String, Object>> accounts(String tenantId, String status, String keyword,
                                                    int page, int pageSize) {
        int current = Math.max(1, page);
        int size = pageSize < 1 ? PageResult.DEFAULT_PAGE_SIZE
                : Math.min(pageSize, PageResult.MAX_PAGE_SIZE);
        long total = mapper.countAccounts(tenantId, status, keyword);
        List<Map<String, Object>> list = mapper.findAccountPage(
                tenantId, status, keyword, size, (long) (current - 1) * size);
        return PageResult.of(list, total, (long) current * size < total);
    }

    public List<Map<String, Object>> roles(String tenantId) {
        return mapper.findRoleList(tenantId);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> createStaff(String tenantId, String loginName, String roleCode,
                                           String operator) {
        requireStaffInput(tenantId, loginName);
        Long roleId = mapper.findRoleId(tenantId, roleCode);
        if (roleId == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "角色不存在");
        }
        String userNo = "U" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        mapper.insertStaff(userNo, tenantId, loginName,
                passwordEncoder.encode(UUID.randomUUID().toString()));
        mapper.insertUserRole(tenantId, userNo, roleId, operator);
        return mapper.findStaff(tenantId, userNo);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> updateStaffRole(String tenantId, String userNo, String roleCode,
                                               String operator) {
        requireStaffInput(tenantId, userNo);
        Long roleId = mapper.findRoleId(tenantId, roleCode);
        if (roleId == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "角色不存在");
        }
        if (mapper.findStaff(tenantId, userNo) == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        mapper.deleteUserRoles(tenantId, userNo);
        mapper.insertUserRole(tenantId, userNo, roleId, operator);
        return mapper.findStaff(tenantId, userNo);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> updateStaffStatus(String tenantId, String userNo, String status) {
        requireStaffInput(tenantId, userNo);
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "账号状态非法");
        }
        if (mapper.updateStaffStatus(tenantId, userNo, status) == 0) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return mapper.findStaff(tenantId, userNo);
    }

    private static void requireStaffInput(String tenantId, String key) {
        if (tenantId == null || tenantId.isBlank() || key == null || key.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
    }

    @Override
    public PageResult<Map<String, Object>> search(AccountQuery query) {
        requireGovernance();
        AccountQuery q = query == null ? new AccountQuery(null, null, null, null, null, null,
                null, null, null, null, null, 1, PageResult.DEFAULT_PAGE_SIZE, null) : query;
        validateRange(q.createdFrom(), q.createdTo());
        validateRange(q.lastLoginFrom(), q.lastLoginTo());
        int size = PageResult.normalizePageSize(q.size());
        int page = PageResult.normalizePage(q.page());
        long offset = (long) (page - 1) * size;
        Map<String, Object> params = params(q, size);
        if (hasText(q.cursor())) {
            applyCursor(params, q.cursor());
        } else if (offset > DEEP_PAGE_LIMIT) {
            // §3.12.1：超过 10000 条必须改用游标，不允许 OFFSET 无限增大
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "深分页请使用游标参数 cursor（上一页最后一条 created_at|主键），"
                            + "OFFSET 上限 " + DEEP_PAGE_LIMIT + "（§3.12.1）");
        } else {
            params.put("offset", offset);
        }
        long total = governanceMapper.countAccountRows(params);
        List<Map<String, Object>> rows = governanceMapper.searchAccountRows(params);
        List<Map<String, Object>> list = rows == null ? List.of() : rows.stream()
                .map(this::normalizeAccountRow).toList();
        boolean hasNext = offset + list.size() < total;
        return PageResult.of(list, total, hasNext);
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> batchDisable(String tenantId, List<String> userNos, String reason,
                                            String operator) {
        requireGovernance();
        if (userNos == null || userNos.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "请选择账号");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "批量停用需填写原因（§3.11.2）");
        }
        if (tenantId != null && !tenantId.isBlank()
                && governanceMapper.countAccountsInTenant(tenantId, userNos) != userNos.size()) {
            // §3.11.3/§3.13.2：批量只允许同主体内，跨主体返回 403 而不是静默跳过
            throw new BizException(CommonErrorCode.NO_PERMISSION, "批量操作仅限同一主体内账号");
        }
        LocalDateTime now = LocalDateTime.now();
        int affected = governanceMapper.batchDisable(
                tenantId == null || tenantId.isBlank() ? resolveTenant(userNos) : tenantId,
                userNos, reason, operator, now);
        governanceMapper.batchRevokeSessions(userNos, "DISABLED", now);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requested", userNos.size());
        result.put("affected", affected);
        result.put("reason", reason);
        return result;
    }

    @Override
    @Transactional(transactionManager = "platformTransactionManager", rollbackFor = Exception.class)
    public Map<String, Object> batchChangeRoles(String tenantId, List<String> userNos,
                                                String roleCode, String operator) {
        requireGovernance();
        if (userNos == null || userNos.isEmpty() || roleCode == null || roleCode.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "账号与角色必填");
        }
        String effectiveTenant = tenantId == null || tenantId.isBlank()
                ? resolveTenant(userNos) : tenantId;
        if (governanceMapper.countAccountsInTenant(effectiveTenant, userNos) != userNos.size()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "批量改角色仅限同一主体内账号");
        }
        // 角色必须存在且必须是本主体的；平台角色不可授予租户账号
        Map<String, Object> role = governanceMapper.findRoleByCode(effectiveTenant, roleCode);
        if (role == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "角色不存在: " + roleCode);
        }
        if (!"ACTIVE".equals(String.valueOf(role.get("status")))) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "角色已停用，不可再授予");
        }
        Long roleId = ((Number) role.get("roleId")).longValue();
        // 目标角色权限集合必须自洽（互斥），避免批量把冲突权限授予一批账号
        List<String> perms = governanceMapper.findRolePermissions(effectiveTenant, roleId);
        com.pay.milipay.identity.domain.PermissionExclusivity.assertNoConflict(perms);
        governanceMapper.deleteUserRolesBatch(effectiveTenant, userNos);
        int affected = governanceMapper.insertUserRoleBatch(effectiveTenant, userNos, roleId, operator);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requested", userNos.size());
        result.put("affected", affected);
        result.put("role_code", roleCode);
        return result;
    }

    @Override
    public byte[] exportCsv(AccountQuery query, String operator, String clientIp) {
        requireGovernance();
        AccountQuery q = query == null ? new AccountQuery(null, null, null, null, null, null,
                null, null, null, null, null, 1, EXPORT_SYNC_LIMIT, null) : query;
        validateRange(q.createdFrom(), q.createdTo());
        Map<String, Object> params = params(q, EXPORT_SYNC_LIMIT);
        params.put("offset", 0L);
        List<Map<String, Object>> rows = governanceMapper.searchAccountRows(params);
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("账号,姓名,手机号,所属主体,角色,数据域,状态,最近登录时间,创建人,创建时间\n");
        for (Map<String, Object> row : rows == null ? List.<Map<String, Object>>of() : rows) {
            Map<String, Object> r = normalizeAccountRow(row);
            csv.append(csvCell(r.get("loginName"))).append(',')
                    .append(csvCell(r.get("realName"))).append(',')
                    .append(csvCell(r.get("mobileMask"))).append(',')
                    .append(csvCell(r.get("subjectName"))).append(',')
                    .append(csvCell(r.get("roleCode"))).append(',')
                    .append(csvCell(r.get("dataScope"))).append(',')
                    .append(csvCell(r.get("status"))).append(',')
                    .append(csvCell(r.get("recentLoginAt"))).append(',')
                    .append(csvCell(r.get("creator"))).append(',')
                    .append(csvCell(r.get("createdAt"))).append('\n');
        }
        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);
        recordExportAudit(operator, clientIp, rows == null ? 0 : rows.size());
        return bytes;
    }

    private void recordExportAudit(String operator, String clientIp, int rowCount) {
        com.pay.milipay.contracts.govern.ExportAuditApi audit =
                exportAuditProvider == null ? null : exportAuditProvider.getIfAvailable();
        if (audit == null) {
            return;
        }
        String exportNo = "ACC" + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 4);
        audit.record(new com.pay.milipay.contracts.govern.ExportAuditApi.Entry(
                exportNo, "ACCOUNT", null, operator, clientIp, rowCount, null));
    }

    private Map<String, Object> params(AccountQuery q, int size) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("tenantId", blankToNull(q.tenantId()));
        params.put("keyword", blankToNull(q.keyword()));
        params.put("status", blankToNull(q.status()));
        params.put("ownerType", blankToNull(q.ownerType()));
        params.put("roleCode", blankToNull(q.roleCode()));
        params.put("createdFrom", q.createdFrom());
        params.put("createdTo", q.createdTo());
        params.put("lastLoginFrom", q.lastLoginFrom());
        params.put("lastLoginTo", q.lastLoginTo());
        params.put("sort", whitelistSort(q.sort()));
        params.put("order", "asc".equalsIgnoreCase(q.order()) ? "asc" : "desc");
        params.put("limit", size);
        params.put("offset", 0L);
        return params;
    }

    /** 排序字段白名单：非白名单直接忽略（回落默认创建时间），不拼 SQL。 */
    private static String whitelistSort(String sort) {
        if (sort == null) {
            return "created_at";
        }
        return switch (sort) {
            case "recent_login_at", "recentLoginAt", "last_login_at", "lastLoginAt" ->
                    "recent_login_at";
            case "status" -> "status";
            default -> "created_at";
        };
    }

    private static void validateRange(LocalDateTime from, LocalDateTime to) {
        if (from != null && to != null && from.isBefore(to.minusDays(MAX_RANGE_DAYS))) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "单次最多查询 " + MAX_RANGE_DAYS + " 天（§3.12.2）");
        }
    }

    /** 游标：{@code ISO时间|主键}；只读解析，格式非法按参数错误。 */
    private static void applyCursor(Map<String, Object> params, String cursor) {
        int sep = cursor.indexOf('|');
        if (sep <= 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "游标格式非法，应为 created_at|id");
        }
        try {
            params.put("cursorCreatedAt", LocalDateTime.parse(cursor.substring(0, sep), CURSOR_TIME));
            params.put("cursorId", Long.parseLong(cursor.substring(sep + 1)));
        } catch (RuntimeException e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "游标格式非法，应为 created_at|id");
        }
    }

    /** 供响应回传下一页游标：最后一条的 created_at + 主键。 */
    public static String cursorOf(Map<String, Object> lastRow) {
        Object created = lastRow.get("createdAt");
        Object id = lastRow.get("id");
        if (created == null || id == null) {
            return null;
        }
        return String.valueOf(created) + "|" + id;
    }

    private Map<String, Object> normalizeAccountRow(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>(row);
        // 兼容前端两套键名：account_no / user_no，real_name / realName
        out.put("account_no", row.get("accountNo"));
        out.put("login_name", row.get("loginName"));
        out.put("real_name", row.get("realName"));
        out.put("mobile_mask", row.get("mobileMask"));
        out.put("subject_no", row.get("subjectNo"));
        out.put("subject_name", row.get("subjectName"));
        out.put("role_code", row.get("roleCode"));
        out.put("data_scope", row.get("dataScope"));
        out.put("recent_login_at", row.get("recentLoginAt"));
        out.put("creator", row.get("creator"));
        out.put("created_at", row.get("createdAt"));
        return out;
    }

    private String resolveTenant(List<String> userNos) {
        if (userNos == null || userNos.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        Map<String, Object> brief = governanceMapper.findAccountBrief(userNos.get(0));
        if (brief == null || brief.get("tenantId") == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return String.valueOf(brief.get("tenantId"));
    }

    private void requireGovernance() {
        if (governanceMapper == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "账号目录仓储未装配");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
