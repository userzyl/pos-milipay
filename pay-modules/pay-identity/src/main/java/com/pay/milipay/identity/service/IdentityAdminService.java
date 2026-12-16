package com.pay.milipay.identity.service;

import com.pay.milipay.identity.*;
import com.pay.milipay.common.api.PageResult;
import java.util.List;
import java.util.Map;

public interface IdentityAdminService {

    public PageResult<Map<String, Object>> accounts(String tenantId, String status, String keyword, int page, int pageSize);
    public List<Map<String, Object>> roles(String tenantId);
    public Map<String, Object> createStaff(String tenantId, String loginName, String roleCode, String operator);
    public Map<String, Object> updateStaffRole(String tenantId, String userNo, String roleCode, String operator);
    public Map<String, Object> updateStaffStatus(String tenantId, String userNo, String status);

    /**
     * §3.11.3 账号目录查询条件。
     *
     * <p>时间区间单次最长 92 天（§3.12.2）；排序字段白名单
     * {@code created_at / recent_login_at / status}，非白名单忽略；默认创建时间倒序 + 主键倒序。</p>
     */
    record AccountQuery(String tenantId, String keyword, String status, String ownerType,
                        String roleCode, java.time.LocalDateTime createdFrom,
                        java.time.LocalDateTime createdTo, java.time.LocalDateTime lastLoginFrom,
                        java.time.LocalDateTime lastLoginTo, String sort, String order,
                        int page, int size, String cursor) {
    }

    /** 账号目录：列、搜索、筛选、排序、分页（§3.11.3）。 */
    PageResult<Map<String, Object>> search(AccountQuery query);

    /** 批量停用（同主体）；返回受影响账号数。 */
    Map<String, Object> batchDisable(String tenantId, List<String> userNos, String reason,
                                     String operator);

    /** 批量改角色（仅同主体内）。 */
    Map<String, Object> batchChangeRoles(String tenantId, List<String> userNos, String roleCode,
                                         String operator);

    /** 批量导出 CSV（≤5000 行同步）；写导出审计。 */
    byte[] exportCsv(AccountQuery query, String operator, String clientIp);
}
