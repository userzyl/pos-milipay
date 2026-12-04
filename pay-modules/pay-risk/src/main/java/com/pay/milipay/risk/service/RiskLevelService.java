package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.domain.RiskGrade;
import com.pay.milipay.risk.domain.RiskPolicy;
import com.pay.milipay.risk.entity.RiskLevelPO;
import com.pay.milipay.risk.mapper.RiskLevelMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 商户风险等级与变更史（01/19 §5.2，26 T-87）。
 *
 * <p>当前等级取最近一条变更记录；无记录视为 LOW（进件初评前的默认）。升档可自动，
 * 降档必须人工确认且单次只能降一档；所有变更追加记录，不覆盖历史。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskLevelService {

    private final RiskLevelMapper levelMapper;

    public RiskLevelService(RiskLevelMapper levelMapper) {
        this.levelMapper = levelMapper;
    }

    /** 当前等级视图；unknown 保留原始值便于排障。 */
    public record LevelState(RiskGrade grade, String raw, LocalDateTime changedAt, RiskPolicy policy) {
    }

    public record ChangeCommand(String tenantId, String mchNo, String targetLevel, Integer score,
                                String basis, String operator, boolean manual) {
    }

    public record AssessCommand(String tenantId, String mchNo, String operator, String basis,
                                boolean complaint, boolean offsite, boolean multiSubject,
                                boolean licenseReady, Integer score) {
    }

    public LevelState current(String tenantId, String mchNo) {
        requireKey(tenantId, mchNo);
        RiskLevelPO latest = levelMapper.selectOne(new QueryWrapper<RiskLevelPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .orderByDesc("changed_at", "id").last("LIMIT 1"));
        if (latest == null) {
            RiskGrade grade = RiskGrade.LOW;
            return new LevelState(grade, grade.code(), null, grade.policy());
        }
        RiskGrade grade = RiskGrade.from(latest.level);
        return new LevelState(grade, latest.level, latest.changedAt, grade.policy());
    }

    /**
     * 变更等级。
     *
     * @param command 变更命令；降档时 manual 必须为 true 且目标只低一档
     * @return 变更后状态
     * @throws BizException 缺少依据/操作人、未人工确认的降档、跨档直降
     */
    public LevelState change(ChangeCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        requireKey(command.tenantId(), command.mchNo());
        if (isBlank(command.basis()) || isBlank(command.operator())) {
            // 变更必须留依据与操作人，否则等级史无法支撑复核
            throw new BizException(CommonErrorCode.PARAM_MISSING, "等级变更必须填写依据与操作人");
        }
        if (isBlank(command.targetLevel())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "目标等级不能为空");
        }
        RiskGrade target = RiskGrade.from(command.targetLevel());
        LevelState current = current(command.tenantId(), command.mchNo());
        if (target == current.grade()) {
            return current;
        }
        if (target.rank() < current.grade().rank()) {
            if (!command.manual()) {
                // 误判降档的代价是资金损失，降档不允许自动发生
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "降档必须人工确认");
            }
            if (current.grade().rank() - target.rank() > 1) {
                // 单次只能降一档，不得从高直降到低
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "单次只能降一档");
            }
        }
        return append(command.tenantId(), command.mchNo(), target,
                current.grade().code(), command.basis(), command.operator(), command.score());
    }

    /**
     * 运行期复评/进件初评。与当前等级取更高档；降档不自动，返回当前状态。
     */
    public LevelState assess(AssessCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        requireKey(command.tenantId(), command.mchNo());
        RiskGrade assessed = RiskGrade.initial(command.complaint(), command.offsite(),
                command.multiSubject(), command.licenseReady());
        LevelState current = current(command.tenantId(), command.mchNo());
        if (assessed.rank() <= current.grade().rank()) {
            return current;
        }
        String basis = isBlank(command.basis()) ? "运行期复评抬档" : command.basis();
        String operator = isBlank(command.operator()) ? "SYSTEM" : command.operator();
        return append(command.tenantId(), command.mchNo(), assessed, current.grade().code(),
                basis, operator, command.score());
    }

    public List<RiskLevelPO> history(String tenantId, String mchNo) {
        requireKey(tenantId, mchNo);
        return levelMapper.selectList(new QueryWrapper<RiskLevelPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .orderByDesc("changed_at", "id"));
    }

    private LevelState append(String tenantId, String mchNo, RiskGrade target, String from,
                              String basis, String operator, Integer score) {
        RiskLevelPO po = new RiskLevelPO();
        po.levelNo = "LV" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.tenantId = tenantId;
        po.mchNo = mchNo;
        po.level = target.code();
        po.changedFrom = from;
        po.score = score;
        po.basis = truncate(basis, 256);
        po.operator = operator;
        po.changedAt = LocalDateTime.now();
        levelMapper.insert(po);
        return new LevelState(target, target.code(), po.changedAt, target.policy());
    }

    private static void requireKey(String tenantId, String mchNo) {
        if (isBlank(tenantId) || isBlank(mchNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
