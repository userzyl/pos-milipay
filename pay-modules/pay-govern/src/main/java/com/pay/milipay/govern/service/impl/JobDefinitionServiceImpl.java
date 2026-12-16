package com.pay.milipay.govern.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.JobDefinitionRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.JobDefinitionPO;
import com.pay.milipay.govern.service.JobDefinitionService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务定义实现（§15.4.2 / B-08）。
 *
 * <p>这里的每一条拒绝都对应文档的一条验收要点，不能"先放过再报警"：
 * <ol>
 *   <li>不填处置手册 → 保存被拒（§15.4.2 新建）；</li>
 *   <li>改分片维度 → 拒绝并提示需发版（§15.4.2 编辑）；</li>
 *   <li>停用唯一退款的补偿任务 → 拒绝并提示受影响单据（§15.4.2 删除）；</li>
 *   <li>资金类单人启用 → 拒绝（§15.4.4 双人）。</li>
 * </ol></p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobDefinitionServiceImpl implements JobDefinitionService {

    /** 6 位 cron（秒 分 时 日 月 周），支持 ? * / , - 与数字字母。 */
    private static final Pattern CRON = Pattern.compile(
            "^[0-9A-Za-z?*/,:\\-\\s]{9,64}$");

    private static final Set<String> CATEGORIES =
            Set.of("FUND", "RECON", "TRADE", "NOTIFY", "ALERT", "MAINT");

    private static final Set<String> DIMENSIONS =
            Set.of("CHANNEL", "MOD", "TENANT", "SINGLE");

    private final JobDefinitionRepository repository;

    public JobDefinitionServiceImpl(JobDefinitionRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<JobDefView> list() {
        List<JobDefinitionPO> rows = repository.selectList(
                new Query<JobDefinitionPO>().orderByAsc("job_code"));
        if (rows != null && !rows.isEmpty()) {
            return rows.stream().map(this::toView).toList();
        }
        // 迁移未执行（如本地 Flyway 关闭）时 job_definition 为空：回落静态登记，
        // 页面仍应看到全部任务定义；状态按“未初始化”说明，不伪造历史执行记录。
        return com.pay.milipay.govern.domain.constant.JobRegistry.all().stream()
                .map(JobDefinitionServiceImpl::fromRegistry)
                .toList();
    }

    private static JobDefView fromRegistry(
            com.pay.milipay.govern.domain.constant.JobRegistry.Definition def) {
        String code = def.code();
        return new JobDefView(code, displayName(code), def.category(), def.financial(),
                def.dimension(), def.cron(), 600, 0, 60, alarmGroup(def.category()),
                "/docs/ops/" + code + ".md", owner(def.category()), "ENABLED", null,
                "静态登记回落：job_definition 未初始化（迁移未执行），执行前请先跑 Flyway");
    }

    private static String alarmGroup(String category) {
        return switch (category == null ? "" : category) {
            case "FUND" -> "fund-oncall";
            case "RECON" -> "recon-oncall";
            case "TRADE" -> "trade-oncall";
            case "NOTIFY" -> "notify-oncall";
            case "ALERT" -> "ops-oncall";
            default -> "ops-oncall";
        };
    }

    private static String owner(String category) {
        return switch (category == null ? "" : category) {
            case "FUND", "RECON" -> "finance";
            case "TRADE" -> "trade";
            case "NOTIFY" -> "notify";
            case "ALERT" -> "ops";
            default -> "ops";
        };
    }

    /** 任务中文名（与 25-定时任务与运维作业一致；静态回落时用于展示）。 */
    static String displayName(String code) {
        return switch (code) {
            case "T-01" -> "结算单生成";
            case "T-02" -> "结算复核提醒";
            case "T-03" -> "分账执行/重试";
            case "T-04" -> "结算结果核对";
            case "T-05" -> "划付执行提醒";
            case "T-06" -> "分润发放";
            case "T-07" -> "账户资金巡检";
            case "T-08" -> "尾差归集";
            case "T-09" -> "尾差台账汇总";
            case "T-10" -> "保证金流水核对";
            case "T-11" -> "对账单文件拉取";
            case "T-12" -> "对账单解析";
            case "T-13" -> "逐笔比对";
            case "T-14" -> "差异入池";
            case "T-15" -> "差异归属检查";
            case "T-16" -> "对账批次归档";
            case "T-17" -> "对账结果汇总上报";
            case "T-18" -> "未知态查单";
            case "T-19" -> "超时关单";
            case "T-20" -> "异常单推进";
            case "T-21" -> "异常池 24h 终态";
            case "T-22" -> "支付结果补偿";
            case "T-23" -> "挂单/关单巡检";
            case "T-24" -> "回调重投";
            case "T-25" -> "商户通知补投";
            case "T-26" -> "短信发送";
            case "T-27" -> "消息推送";
            case "T-28" -> "指标巡检";
            case "T-29" -> "阈值判定";
            case "T-30" -> "告警升级";
            case "T-31" -> "号源健康刷新";
            case "T-32" -> "证书到期预警";
            case "T-33" -> "租户欠费巡检/降档";
            case "T-34" -> "风险巡检计划提醒";
            case "T-35" -> "日切";
            case "T-36" -> "归档";
            case "T-37" -> "补归档";
            case "T-38" -> "数据清理";
            case "T-39" -> "路由自动降级";
            case "T-LIFECYCLE" -> "租户生命周期推进";
            case "T-REFUND-QUERY" -> "退款未知态查单";
            case "T-APPLYMENT-POLL" -> "进件回执轮询";
            case "T-SETTLE-PAYIN" -> "结算入账";
            case "T-GUARANTEE-COMPENSATE" -> "保证金抵扣补偿";
            case "T-KYC-REVIEW" -> "KYC 到期复评";
            case "T-QUALIFICATION-EXPIRE" -> "资质到期预警";
            case "T-FREEZE-EXPIRE" -> "冻结到期释放";
            case "T-BALANCE-PATROL" -> "每日余额巡检";
            case "T-PAYOUT-ARCHIVE" -> "划付回单归档（5 年）";
            case "T-RECON-AUTO-REGISTER" -> "对账已登记自动推进";
            default -> code;
        };
    }

    @Override
    public JobDefView detail(String jobCode) {
        return toView(require(jobCode));
    }

    @Override
    @Transactional
    public JobDefView create(CreateCommand command) {
        if (command == null || isBlank(command.jobCode()) || isBlank(command.jobName())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "任务编码与名称必填");
        }
        String code = command.jobCode().trim().toUpperCase(Locale.ROOT);
        if (repository.selectCount(new Query<JobDefinitionPO>().eq("job_code", code)) > 0) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "任务编码已存在: " + code);
        }
        String category = normalizeCategory(command.category());
        String dimension = normalizeDimension(command.dimension());
        validateCron(command.cronExpr());
        // §15.4.2：无处置手册不得保存——没有手册的任务出问题时没人知道怎么处置
        if (isBlank(command.handbookUrl())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "处置手册链接必填");
        }
        boolean financial = Boolean.TRUE.equals(command.financial());
        if (financial) {
            requireDualPerson(command.submitter(), command.confirmer(), "资金类任务新建");
        }
        JobDefinitionPO po = new JobDefinitionPO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = blankToDefault(command.submitter(), "system");
        po.jobCode = code;
        po.jobName = command.jobName();
        po.category = category;
        po.financial = financial ? 1 : 0;
        po.dimension = dimension;
        po.cronExpr = command.cronExpr().trim();
        po.timeoutSeconds = command.timeoutSeconds() == null ? 600 : command.timeoutSeconds();
        po.retryTimes = command.retryTimes() == null ? 0 : command.retryTimes();
        po.retryBackoffSeconds = command.retryBackoffSeconds() == null
                ? 60 : command.retryBackoffSeconds();
        po.alarmGroup = command.alarmGroup();
        po.handbookUrl = command.handbookUrl();
        po.owner = command.owner();
        po.status = financial ? "DISABLED" : "ENABLED";
        po.remark = command.remark();
        repository.insert(po);
        return toView(po);
    }

    @Override
    @Transactional
    public JobDefView edit(EditCommand command) {
        if (command == null || isBlank(command.jobCode())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        JobDefinitionPO po = require(command.jobCode());
        // 分片维度不在白名单内：EditCommand 根本不接收该字段，
        // 调用方若试图改需要发版（§15.4.2：分片参数变更必须发版）
        if (!isBlank(command.cronExpr())) {
            validateCron(command.cronExpr());
            // 资金类改 cron 须审批 + 双人（§15.4.4 频率变更）
            if (po.financial != null && po.financial == 1) {
                if (isBlank(command.opNo())) {
                    throw new BizException(CommonErrorCode.PARAM_MISSING,
                            "资金类任务变更 cron 必须提供审批单号");
                }
                requireDualPerson(command.submitter(), command.confirmer(), "资金类任务变更频率");
            }
            po.cronExpr = command.cronExpr().trim();
        }
        if (command.timeoutSeconds() != null) {
            po.timeoutSeconds = command.timeoutSeconds();
        }
        if (command.retryTimes() != null) {
            po.retryTimes = command.retryTimes();
        }
        if (command.retryBackoffSeconds() != null) {
            po.retryBackoffSeconds = command.retryBackoffSeconds();
        }
        if (command.alarmGroup() != null) {
            po.alarmGroup = command.alarmGroup();
        }
        if (command.owner() != null) {
            po.owner = command.owner();
        }
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = blankToDefault(command.submitter(), "system");
        po.version = po.version == null ? 1 : po.version + 1;
        repository.updateById(po);
        return toView(po);
    }

    @Override
    @Transactional
    public JobDefView disable(String jobCode, String reason, String operator) {
        JobDefinitionPO po = require(jobCode);
        if (!isBlank(po.exclusiveDuty)) {
            // §15.4.2：停用前校验"是否唯一承担该职责的任务"
            long alternates = repository.selectCount(new Query<JobDefinitionPO>()
                    .eq("exclusive_duty", po.exclusiveDuty)
                    .eq("status", "ENABLED"));
            if (alternates <= 1) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "停用后 " + po.exclusiveDuty + " 类单据将无人处理，拒绝停用");
            }
        }
        po.status = "DISABLED";
        po.remark = appendReason(po.remark, reason, operator);
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = blankToDefault(operator, "system");
        repository.updateById(po);
        return toView(po);
    }

    @Override
    @Transactional
    public JobDefView enable(String jobCode, String submitter, String confirmer) {
        JobDefinitionPO po = require(jobCode);
        if (po.financial != null && po.financial == 1) {
            requireDualPerson(submitter, confirmer, "资金类任务启用");
        }
        po.status = "ENABLED";
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = blankToDefault(submitter, "system");
        repository.updateById(po);
        return toView(po);
    }

    @Override
    @Transactional
    public JobDefView copy(String sourceJobCode, String newJobCode, String newJobName,
                           String operator) {
        JobDefinitionPO source = require(sourceJobCode);
        String code = newJobCode == null ? "" : newJobCode.trim().toUpperCase(Locale.ROOT);
        if (code.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "新任务编码必填");
        }
        if (repository.selectCount(new Query<JobDefinitionPO>().eq("job_code", code)) > 0) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "任务编码已存在: " + code);
        }
        JobDefinitionPO copy = new JobDefinitionPO();
        LocalDateTime now = LocalDateTime.now();
        copy.version = 0;
        copy.createdAt = now;
        copy.updatedAt = now;
        copy.createdBy = blankToDefault(operator, "system");
        copy.jobCode = code;
        copy.jobName = isBlank(newJobName) ? source.jobName + "（副本）" : newJobName;
        copy.category = source.category;
        copy.financial = source.financial;
        copy.dimension = source.dimension;
        copy.cronExpr = source.cronExpr;
        copy.timeoutSeconds = source.timeoutSeconds;
        copy.retryTimes = source.retryTimes;
        copy.retryBackoffSeconds = source.retryBackoffSeconds;
        copy.alarmGroup = source.alarmGroup;
        copy.handbookUrl = source.handbookUrl;
        copy.owner = source.owner;
        // §15.4.2 复制：默认 DISABLED，须人工确认后启用
        copy.status = "DISABLED";
        copy.remark = "复制自 " + source.jobCode;
        repository.insert(copy);
        return toView(copy);
    }

    private JobDefinitionPO require(String jobCode) {
        if (isBlank(jobCode)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        JobDefinitionPO po = repository.selectOne(new Query<JobDefinitionPO>()
                .eq("job_code", jobCode.trim().toUpperCase(Locale.ROOT)).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "任务定义不存在: " + jobCode);
        }
        return po;
    }

    private static String normalizeCategory(String category) {
        String value = category == null ? "" : category.trim().toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(value)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "任务类别只能是 " + CATEGORIES);
        }
        return value;
    }

    private static String normalizeDimension(String dimension) {
        String value = dimension == null ? "" : dimension.trim().toUpperCase(Locale.ROOT);
        if (!DIMENSIONS.contains(value)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "分片维度只能是 " + DIMENSIONS + "（变更需发版）");
        }
        return value;
    }

    private static void validateCron(String cron) {
        if (isBlank(cron) || !CRON.matcher(cron.trim()).matches()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "调度表达式非法: " + cron);
        }
        String[] parts = cron.trim().split("\\s+");
        if (parts.length != 6 && parts.length != 7) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "调度表达式必须是 6 位（秒级）");
        }
    }

    private static void requireDualPerson(String submitter, String confirmer, String action) {
        if (isBlank(submitter) || isBlank(confirmer) || submitter.equals(confirmer)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, action + "必须双人（提交人 ≠ 确认人）");
        }
    }

    private JobDefView toView(JobDefinitionPO po) {
        return new JobDefView(po.jobCode, po.jobName, po.category,
                po.financial != null && po.financial == 1, po.dimension, po.cronExpr,
                po.timeoutSeconds == null ? 600 : po.timeoutSeconds,
                po.retryTimes == null ? 0 : po.retryTimes,
                po.retryBackoffSeconds == null ? 60 : po.retryBackoffSeconds,
                po.alarmGroup, po.handbookUrl, po.owner, po.status, po.exclusiveDuty, po.remark);
    }

    private static String appendReason(String remark, String reason, String operator) {
        String suffix = "[停用] " + (reason == null ? "" : reason) + " @" + operator;
        return isBlank(remark) ? suffix : remark + " | " + suffix;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToDefault(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }
}
