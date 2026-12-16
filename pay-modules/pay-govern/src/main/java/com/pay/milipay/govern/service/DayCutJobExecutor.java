package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.mapper.OpsQueryMapper;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-35 日切（维护类，平台单实例，25 §1.1）。
 *
 * <p>把上一业务日写入配置中心 {@code accounting.last_closed_day} 作为日切标记；
 * 只允许一个实例执行，其它实例（shardNo ≠ 0）空跑并记录。同日重复执行幂等跳过。
 * 日切任务禁止重跑（JobService 已把 T-35 列入 NO_RERUN）。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class DayCutJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(DayCutJobExecutor.class);
    static final String KEY = "accounting.last_closed_day";
    private static final DateTimeFormatter BASIC = DateTimeFormatter.BASIC_ISO_DATE;

    private final OpsQueryMapper opsMapper;
    private final ConfigService configService;

    public DayCutJobExecutor(OpsQueryMapper opsMapper, ConfigService configService) {
        this.opsMapper = opsMapper;
        this.configService = configService;
    }

    @Override
    public String jobCode() {
        return "T-35";
    }

    @Override
    public Result execute(Integer shardNo) {
        if (shardNo != null && shardNo != 0) {
            return new Result(true, 0, 0, "platform single instance: shard " + shardNo + " skipped");
        }
        String targetDay = LocalDate.now().minusDays(1).format(BASIC);
        try {
            String current = opsMapper.selectConfigValue("ENV", "", KEY);
            if (targetDay.equals(current)) {
                return new Result(true, 0, 0, "day cut already closed for " + targetDay);
            }
            configService.publish(new ConfigService.PublishCommand(
                    "ENV", "", KEY, targetDay, false, "T-35",
                    "日切：账务日切换到 " + targetDay));
        } catch (RuntimeException e) {
            log.warn("T-35 day cut failed targetDay={} err={}", targetDay, e.toString());
            return new Result(false, 0, 0, "day cut failed: " + e);
        }
        return new Result(true, 1, 0, "day cut closed " + targetDay);
    }
}
