package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.domain.RiskGrade;
import com.pay.milipay.risk.entity.RiskInspectionPO;
import com.pay.milipay.risk.mapper.RiskInspectionMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 商户巡检（01/19 §5.3，26 T-88）。
 *
 * <p>定期巡检按等级周期生成下次时间（HIGH 6 个月 / MID 12 / LOW 24）；触发式巡检 7 天内完成，
 * 满足 §5.2.1 的触发式复评时限。巡检结论本身不直接改等级，改等级走 {@link RiskLevelService}。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskInspectionService {

    private static final Set<String> TYPES = Set.of("PERIODIC", "TRIGGERED");
    private static final Set<String> RESULTS = Set.of("PASS", "WARN", "FAIL");

    private final RiskInspectionMapper inspectionMapper;
    private final RiskLevelService levelService;

    public RiskInspectionService(RiskInspectionMapper inspectionMapper, RiskLevelService levelService) {
        this.inspectionMapper = inspectionMapper;
        this.levelService = levelService;
    }

    public record InspectCommand(String tenantId, String mchNo, String inspectType, String triggerRef,
                                 String result, String findings, String inspector,
                                 LocalDateTime inspectedAt) {
    }

    /**
     * 记录一次巡检。
     *
     * @param command 巡检命令；triggered 必须有 trigger_ref
     * @return 巡检记录
     */
    public RiskInspectionPO create(InspectCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String type = upper(command.inspectType());
        if (type == null || !TYPES.contains(type)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "巡检类型必须是 PERIODIC 或 TRIGGERED");
        }
        String result = upper(command.result());
        if (result == null || !RESULTS.contains(result)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "巡检结论必须是 PASS/WARN/FAIL");
        }
        if (isBlank(command.inspector())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "巡检人不能为空");
        }
        if ("TRIGGERED".equals(type) && isBlank(command.triggerRef())) {
            // 触发式巡检必须能说清由什么触发，否则无法复核
            throw new BizException(CommonErrorCode.PARAM_MISSING, "触发式巡检必须提供触发来源");
        }

        LocalDateTime inspectedAt = command.inspectedAt() == null ? LocalDateTime.now() : command.inspectedAt();
        RiskGrade grade = levelService.current(command.tenantId(), command.mchNo()).grade();
        LocalDateTime nextAt = "TRIGGERED".equals(type)
                ? inspectedAt.plusDays(7)
                : inspectedAt.plusMonths(grade.policy().inspectionMonths());

        RiskInspectionPO po = new RiskInspectionPO();
        po.inspectNo = "RI" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = command.tenantId();
        po.mchNo = command.mchNo();
        po.inspectType = type;
        po.triggerRef = command.triggerRef();
        po.result = result;
        po.findings = command.findings();
        po.inspector = command.inspector();
        po.inspectedAt = inspectedAt;
        po.nextAt = nextAt;
        inspectionMapper.insert(po);
        return po;
    }

    public List<RiskInspectionPO> list(String tenantId, String mchNo) {
        QueryWrapper<RiskInspectionPO> query = new QueryWrapper<RiskInspectionPO>()
                .orderByDesc("inspected_at");
        if (!isBlank(tenantId)) {
            query.eq("tenant_id", tenantId);
        }
        if (!isBlank(mchNo)) {
            query.eq("mch_no", mchNo);
        }
        return inspectionMapper.selectList(query);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }
}
