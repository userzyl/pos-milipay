package com.pay.milipay.identity.service;

import com.pay.milipay.identity.domain.ProvisionOrchestration;
import java.util.List;

/**
 * §3.11.6 B-14 开通即初始化：五步编排 + 补偿。
 *
 * <p>不是"同事务"——跨 platform/tenant 两库做不到真原子，实现采用可观测中间态
 * {@code PROVISIONING} + 幂等重试。语义上仍然满足"不允许主体存在但无人能登录"：
 * 失败的主体处于 PROVISIONING，登录被拒，重试补齐。</p>
 */
public interface ProvisionService {

    /** 开通结果。 */
    record ProvisionResult(String businessKey, String ownerType, String ownerNo, String adminUserNo,
                           String ownerStatus, ProvisionOrchestration.Step reached,
                           boolean success, String errorMessage) {
    }

    /**
     * 执行开通五步。
     *
     * @param scene       场景（决定必达步骤）
     * @param ownerType   SP / MCH / DIRECT
     * @param ownerNo     主体编号
     * @param tenantId    主体所属租户
     * @param adminLogin  管理员登录名
     * @param adminMobileHash 管理员手机号哈希
     * @param adminMobileMask 管理员手机号掩码
     * @param roleCode    管理员角色码
     * @param operator    操作人
     */
    ProvisionResult provision(ProvisionOrchestration.Scene scene, String ownerType, String ownerNo,
                              String tenantId, String adminLogin, String adminMobileHash,
                              String adminMobileMask, String roleCode, String operator);

    /** 重试所有待补偿的开通（幂等，按 business_key 去重）。 */
    List<ProvisionResult> retryPending(int limit);

    /** 查询某主体的开通状态。 */
    ProvisionResult status(String businessKey);
}
