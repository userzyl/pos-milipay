package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.domain.RiskHash;
import com.pay.milipay.risk.entity.RiskListPO;
import com.pay.milipay.risk.mapper.RiskListMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 名单库管理（01/19 §3）。
 *
 * <p>只存对象值 SHA-256 与掩码，不存明文；同一 (类型, 对象类型, 摘要, 范围, 租户) 重复登记按幂等处理，
 * 已移除/过期记录可被重新激活。名单必须有失效时间或明确长期，移除走状态而非物理删除。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskListService {

    private static final Set<String> LIST_TYPES = Set.of("BLACK", "WHITE", "WATCH");
    private static final Set<String> OBJECT_TYPES = Set.of("MCH", "USER", "IP", "DEVICE", "CARD");

    private final RiskListMapper listMapper;

    public RiskListService(RiskListMapper listMapper) {
        this.listMapper = listMapper;
    }

    /** 登记命令；objectValue 为明文，只在服务内部摘要后丢弃。 */
    public record AddListCommand(String listType, String objectType, String objectValue,
                                 String objectMask, String scope, String tenantId, String source,
                                 LocalDateTime effectiveFrom, LocalDateTime expireAt) {
    }

    /**
     * 登记名单。
     *
     * @param command 登记命令
     * @return 生效的名单行（重复登记返回已有行）
     */
    public RiskListPO add(AddListCommand command) {
        if (command == null || isBlank(command.objectValue())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String listType = upper(command.listType());
        if (listType == null || !LIST_TYPES.contains(listType)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "名单类型必须是 BLACK/WHITE/WATCH");
        }
        String objectType = upper(command.objectType());
        if (objectType == null || !OBJECT_TYPES.contains(objectType)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "对象类型必须是 MCH/USER/IP/DEVICE/CARD");
        }
        String scope = isBlank(command.scope()) ? "PLATFORM" : upper(command.scope());
        if (!"PLATFORM".equals(scope) && !"TENANT".equals(scope)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "范围必须是 PLATFORM 或 TENANT");
        }
        String tenantId = "TENANT".equals(scope) ? command.tenantId() : null;
        if ("TENANT".equals(scope) && isBlank(tenantId)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "租户范围名单必须指定 tenant_id");
        }

        String hash = RiskHash.sha256Hex(command.objectValue().trim());
        RiskListPO existing = listMapper.selectOne(new QueryWrapper<RiskListPO>()
                .eq("list_type", listType)
                .eq("object_type", objectType)
                .eq("object_hash", hash)
                .eq("scope", scope)
                .eq("tenant_id", tenantId)
                .last("LIMIT 1"));
        if (existing != null) {
            // 唯一键已存在：重新激活而不是报错，避免运营重复点提交产生噪音
            existing.status = "ACTIVE";
            existing.expireAt = command.expireAt();
            existing.objectMask = command.objectMask();
            existing.updatedAt = LocalDateTime.now();
            listMapper.updateById(existing);
            return existing;
        }

        RiskListPO po = new RiskListPO();
        po.listNo = "RL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.listType = listType;
        po.objectType = objectType;
        po.objectHash = hash;
        po.objectMask = command.objectMask();
        po.scope = scope;
        po.tenantId = tenantId;
        po.source = isBlank(command.source()) ? "MANUAL" : upper(command.source());
        po.effectiveFrom = command.effectiveFrom() == null ? LocalDateTime.now() : command.effectiveFrom();
        po.expireAt = command.expireAt();
        po.status = "ACTIVE";
        listMapper.insert(po);
        return po;
    }

    /** 移除名单（状态置 REMOVED，保留依据与历史）；命中记录的规则版本不受影响。 */
    public void remove(String listNo) {
        if (isBlank(listNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        RiskListPO po = listMapper.selectOne(new QueryWrapper<RiskListPO>()
                .eq("list_no", listNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        po.status = "REMOVED";
        po.updatedAt = LocalDateTime.now();
        listMapper.updateById(po);
    }

    public List<RiskListPO> list(String listType, String tenantId) {
        QueryWrapper<RiskListPO> query = new QueryWrapper<RiskListPO>().orderByDesc("id");
        if (!isBlank(listType)) {
            query.eq("list_type", upper(listType));
        }
        if (!isBlank(tenantId)) {
            query.and(w -> w.eq("tenant_id", tenantId).or().eq("scope", "PLATFORM"));
        }
        return listMapper.selectList(query);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }
}
