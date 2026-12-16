package com.pay.milipay.risk.service;

import com.pay.milipay.risk.domain.enums.RiskGrade;
import com.pay.milipay.risk.domain.policy.RiskPolicy;
import com.pay.milipay.risk.repository.model.RiskLevelPO;
import java.time.LocalDateTime;
import java.util.List;

public interface RiskLevelService {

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
    public LevelState current(String tenantId, String mchNo);
    public LevelState change(ChangeCommand command);
    public LevelState assess(AssessCommand command);
    public List<RiskLevelPO> history(String tenantId, String mchNo);
}
