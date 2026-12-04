package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.entity.EvidencePackagePO;
import com.pay.milipay.risk.mapper.EvidencePackageMapper;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 取证包生成记录（01/19 §8.2，26 T-91）。
 *
 * <p>只有白名单岗位可生成，且必须填写审批人；包摘要 file_hash 生成后固化，后续不得修改。
 * 生成记录保留 5 年（留存执行由归档任务负责，不在本服务内删除）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class EvidencePackageService {

    private final EvidencePackageMapper packageMapper;
    private final Set<String> generatorRoles;

    public EvidencePackageService(EvidencePackageMapper packageMapper,
                                  @Value("${pay.risk.evidence-generator-roles:RISK_COMPLIANCE,PLATFORM_ADMIN}")
                                  String roles) {
        this.packageMapper = packageMapper;
        this.generatorRoles = Arrays.stream(roles.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(s -> s.toUpperCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    public record GenerateCommand(String tenantId, String holdNo, String scope, Integer rowCnt,
                                  String fileRef, String fileHash, String generatedBy,
                                  String approvedBy, String purpose, List<String> generatorRoles) {
    }

    /**
     * 生成取证包记录。
     *
     * @param command 生成命令；generatorRoles 来自会话声明，任一命中白名单即可，不接受前端自报
     * @return 取证包记录
     */
    public EvidencePackagePO generate(GenerateCommand command) {
        if (command == null || isBlank(command.scope()) || isBlank(command.fileRef())
                || isBlank(command.fileHash()) || isBlank(command.generatedBy())
                || isBlank(command.approvedBy()) || isBlank(command.purpose())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        boolean allowed = command.generatorRoles() != null && command.generatorRoles().stream()
                .filter(r -> r != null && !r.isBlank())
                .map(r -> r.trim().toUpperCase(Locale.ROOT))
                .anyMatch(generatorRoles::contains);
        if (!allowed) {
            // 非指定岗位直接拒绝，不能靠前端隐藏按钮
            throw new BizException(CommonErrorCode.NO_PERMISSION, "当前岗位不允许生成取证包");
        }
        EvidencePackagePO po = new EvidencePackagePO();
        po.packageNo = "EP" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.holdNo = command.holdNo();
        po.tenantId = command.tenantId();
        po.scope = truncate(command.scope(), 256);
        po.rowCnt = command.rowCnt();
        po.fileRef = command.fileRef();
        po.fileHash = command.fileHash();
        po.generatedBy = command.generatedBy();
        po.approvedBy = command.approvedBy();
        po.purpose = truncate(command.purpose(), 256);
        po.generatedAt = LocalDateTime.now();
        packageMapper.insert(po);
        return po;
    }

    public List<EvidencePackagePO> list(String tenantId, String holdNo) {
        QueryWrapper<EvidencePackagePO> query = new QueryWrapper<EvidencePackagePO>()
                .orderByDesc("generated_at");
        if (!isBlank(tenantId)) {
            query.eq("tenant_id", tenantId);
        }
        if (!isBlank(holdNo)) {
            query.eq("hold_no", holdNo);
        }
        return packageMapper.selectList(query);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
