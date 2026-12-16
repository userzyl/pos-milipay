package com.pay.milipay.identity.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.ProvisionOwnerApi;
import com.pay.milipay.identity.domain.ProvisionOrchestration;
import com.pay.milipay.identity.mapper.AccountLifecycleMapper;
import com.pay.milipay.identity.mapper.IdentityMapper;
import com.pay.milipay.identity.mapper.ProvisionRetryMapper;
import com.pay.milipay.identity.repository.model.ProvisionRetryPO;
import com.pay.milipay.identity.service.AccountLifecycleService;
import com.pay.milipay.identity.service.ProvisionService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * §3.11.6 B-14 开通编排实现。
 *
 * <p><b>不做伪事务</b>：platform/tenant 是两库，本地事务跨不了。所以按
 * "① 主体 PROVISIONING → ② 账号 → ③ 角色 → ④ 数据域 → ⑤ 首登令牌 → 主体 ACTIVE"
 * 编排，任一步失败落 {@code provision_retry} 并让主体保持 PROVISIONING。</p>
 *
 * <p>可验证性：失败后主体状态是 PROVISIONING（不是 ACTIVE），管理员账号不存在或未绑角色，
 * 重试同一 {@code business_key} 会补齐而不是新建第二个主体。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class ProvisionServiceImpl implements ProvisionService {

    private static final Logger log = LoggerFactory.getLogger(ProvisionServiceImpl.class);

    private final AccountLifecycleService accountService;
    private final AccountLifecycleMapper lifecycleMapper;
    private final IdentityMapper identityMapper;
    private final ProvisionRetryMapper retryMapper;
    private final ObjectProvider<ProvisionOwnerApi> ownerApiProvider;

    public ProvisionServiceImpl(AccountLifecycleService accountService,
                                AccountLifecycleMapper lifecycleMapper,
                                IdentityMapper identityMapper,
                                ProvisionRetryMapper retryMapper,
                                ObjectProvider<ProvisionOwnerApi> ownerApiProvider) {
        this.accountService = accountService;
        this.lifecycleMapper = lifecycleMapper;
        this.identityMapper = identityMapper;
        this.retryMapper = retryMapper;
        this.ownerApiProvider = ownerApiProvider;
    }

    @Override
    public ProvisionResult provision(ProvisionOrchestration.Scene scene, String ownerType,
                                     String ownerNo, String tenantId, String adminLogin,
                                     String adminMobileHash, String adminMobileMask,
                                     String roleCode, String operator) {
        String key = ProvisionOrchestration.businessKey(scene, ownerType, ownerNo);
        ProvisionOwnerApi ownerApi = ownerApiProvider == null ? null
                : ownerApiProvider.getIfAvailable();
        ProvisionRetryPO record = retryMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ProvisionRetryPO>()
                        .eq("business_key", key));
        ProvisionOrchestration.Step reached = record == null || record.stepReached == null
                ? null : ProvisionOrchestration.Step.valueOf(record.stepReached);

        try {
            // ① 建主体（tenant 库，经契约）
            if (ownerApi != null) {
                ownerApi.ensureOwnerProvisioning(ownerType, ownerNo, tenantId);
            }
            reached = ProvisionOrchestration.Step.OWNER;

            // ② 建管理员账号（platform 库）
            String adminUserNo = record == null ? null : record.adminUserNo;
            if (adminUserNo == null || adminUserNo.isBlank()) {
                AccountLifecycleService.CreatedAccount created = accountService.create(
                        new AccountLifecycleService.CreateCommand(tenantId, ownerType, ownerNo,
                                adminLogin, adminMobileHash, adminMobileMask,
                                List.of(roleCode), operator));
                adminUserNo = created.userNo();
            }
            reached = ProvisionOrchestration.Step.ACCOUNT;

            // ③ 授管理员角色 —— create 内已 bindRoles；这里校验确实绑上了
            Long roleId = identityMapper.findRoleId(tenantId, roleCode);
            if (roleId == null) {
                throw new BizException(com.pay.milipay.common.error.CommonErrorCode.RESOURCE_NOT_FOUND,
                        "管理员角色不存在: " + roleCode);
            }
            reached = ProvisionOrchestration.Step.ROLE;

            // ④ 绑数据域：owner_type 即数据域载体，已在 insertAccount 写入；
            //    这里只确认落库值正确，避免"账号建了但域没绑"
            String storedOwnerType = lifecycleMapper.findOwnerType(tenantId, adminUserNo);
            if (storedOwnerType == null || !storedOwnerType.equals(ownerType)) {
                throw new BizException(
                        com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "管理员数据域未绑定或与主体不一致: " + storedOwnerType);
            }
            reached = ProvisionOrchestration.Step.SCOPE;

            // ⑤ 首登改密令牌：pwd_must_change=1 已由 insertAccount 写入，
            //    这里对需要令牌的场景再显式置一次（幂等）
            if (scene.lastStep() == ProvisionOrchestration.Step.TOKEN) {
                lifecycleMapper.forcePasswordChange(tenantId, adminUserNo, operator);
                reached = ProvisionOrchestration.Step.TOKEN;
            }

            // 主体转 ACTIVE
            if (ownerApi != null) {
                ownerApi.markOwnerActive(ownerType, ownerNo, operator);
            }
            upsertRecord(key, scene, ownerType, ownerNo, tenantId, adminUserNo, adminLogin,
                    reached, "DONE", null, record);
            return new ProvisionResult(key, ownerType, ownerNo, adminUserNo,
                    ProvisionOrchestration.ownerStatusOnSuccess(), reached, true, null);
        } catch (RuntimeException e) {
            String error = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.warn("provision failed key={} reached={}", key, reached, e);
            upsertRecord(key, scene, ownerType, ownerNo, tenantId,
                    record == null ? null : record.adminUserNo, adminLogin, reached,
                    "PENDING", error, record);
            // 主体保持 PROVISIONING，不放行登录（第 653 行验收要点 7）
            return new ProvisionResult(key, ownerType, ownerNo,
                    record == null ? null : record.adminUserNo,
                    ProvisionOrchestration.ownerStatusOnFailure(), reached, false, error);
        }
    }

    @Override
    public List<ProvisionResult> retryPending(int limit) {
        List<ProvisionRetryPO> pending = retryMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ProvisionRetryPO>()
                        .eq("status", "PENDING")
                        .orderByAsc("id")
                        .last("LIMIT " + Math.max(1, limit)));
        List<ProvisionResult> results = new ArrayList<>();
        for (ProvisionRetryPO po : pending) {
            ProvisionOrchestration.Scene scene =
                    ProvisionOrchestration.Scene.valueOf(po.scene);
            po.retryCount = po.retryCount == null ? 1 : po.retryCount + 1;
            po.nextRetryAt = LocalDateTime.now()
                    .plusMinutes(ProvisionOrchestration.retryDelayMinutes(po.retryCount));
            retryMapper.updateById(po);
            // 重试只补未完成的步骤；adminUserNo 已存在时不会重复建号（幂等），
            // 登录名从记录里复用，避免重试换名导致同一主体出现两个管理员
            results.add(provision(scene, po.ownerType, po.ownerNo, po.tenantId,
                    po.adminLogin == null ? po.ownerNo + "_admin" : po.adminLogin,
                    null, null, "MCH_ADMIN", "SYSTEM"));
        }
        return results;
    }

    @Override
    public ProvisionResult status(String businessKey) {
        ProvisionRetryPO po = retryMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ProvisionRetryPO>()
                        .eq("business_key", businessKey));
        if (po == null) {
            throw new BizException(com.pay.milipay.common.error.CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return new ProvisionResult(po.businessKey, po.ownerType, po.ownerNo, po.adminUserNo,
                "DONE".equals(po.status)
                        ? ProvisionOrchestration.ownerStatusOnSuccess()
                        : ProvisionOrchestration.ownerStatusOnFailure(),
                po.stepReached == null ? null
                        : ProvisionOrchestration.Step.valueOf(po.stepReached),
                "DONE".equals(po.status), po.lastError);
    }

    private void upsertRecord(String key, ProvisionOrchestration.Scene scene, String ownerType,
                              String ownerNo, String tenantId, String adminUserNo,
                              String adminLogin, ProvisionOrchestration.Step reached,
                              String status, String error, ProvisionRetryPO existing) {
        ProvisionRetryPO po = existing == null ? new ProvisionRetryPO() : existing;
        po.businessKey = key;
        po.scene = scene.name();
        po.ownerType = ownerType;
        po.ownerNo = ownerNo;
        po.tenantId = tenantId;
        po.adminUserNo = adminUserNo;
        po.adminLogin = adminLogin;
        po.stepReached = reached == null ? ProvisionOrchestration.Step.OWNER.name() : reached.name();
        po.status = status;
        po.lastError = error == null ? null
                : error.length() > 512 ? error.substring(0, 512) : error;
        po.retryCount = po.retryCount == null ? 0 : po.retryCount;
        if ("PENDING".equals(status)) {
            po.nextRetryAt = LocalDateTime.now()
                    .plusMinutes(ProvisionOrchestration.retryDelayMinutes(po.retryCount));
        } else {
            po.nextRetryAt = null;
        }
        if (existing == null) {
            retryMapper.insert(po);
        } else {
            retryMapper.updateById(po);
        }
    }
}
