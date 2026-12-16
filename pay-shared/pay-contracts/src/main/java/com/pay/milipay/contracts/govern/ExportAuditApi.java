package com.pay.milipay.contracts.govern;

/**
 * 导出行为审计端口（B6c-R2）：跨模块导出（如结算单下载）只上报审计事实，落库归 pay-govern。
 * 不走 HTTP 互调，不共享事务；审计失败由调用方决定是否拒绝导出。
 */
public interface ExportAuditApi {

    /**
     * 一条导出审计事实。
     *
     * @param exportNo   导出号/单号（结算单下载为 settle_no）
     * @param exportType 类型（TRADE / SETTLE ...）
     * @param tenantId   租户；为空按 ALL 记录
     * @param operator   操作人（账号）
     * @param clientIp   来源 IP，可为空
     * @param rowCnt     导出行数；失败时为空
     * @param failReason 失败原因；成功为空
     */
    record Entry(String exportNo, String exportType, String tenantId, String operator,
                 String clientIp, Integer rowCnt, String failReason) {
    }

    void record(Entry entry);
}
