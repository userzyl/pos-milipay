package com.pay.milipay.channel.service.impl;

import com.pay.milipay.channel.repository.Query;
import com.pay.milipay.channel.repository.SourceCapacityRepository;
import com.pay.milipay.channel.repository.model.SourceCapacityPO;
import com.pay.milipay.channel.service.CapacityReservationService;
import com.pay.milipay.contracts.channel.CapacityReservationApi;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 号源容量预占契约实现（CHN-03）：日额度取临时额度（未过期）优先，其次日额度；未配置不限制。
 */
@Service
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class CapacityReservationApiImpl implements CapacityReservationApi {

    private final CapacityReservationService reservationService;
    private final SourceCapacityRepository capacityMapper;

    public CapacityReservationApiImpl(CapacityReservationService reservationService,
                                      SourceCapacityRepository capacityMapper) {
        this.reservationService = reservationService;
        this.capacityMapper = capacityMapper;
    }

    @Override
    public boolean reserve(String sourceNo, long amountFen, long ttlSeconds) {
        if (sourceNo == null || sourceNo.isBlank() || amountFen <= 0) {
            return false;
        }
        long limit = dailyLimit(sourceNo);
        return reservationService.reserve(sourceNo, limit, amountFen, ttlSeconds);
    }

    @Override
    public long release(String sourceNo, long amountFen) {
        if (sourceNo == null || sourceNo.isBlank() || amountFen <= 0) {
            return 0L;
        }
        return reservationService.release(sourceNo, amountFen);
    }

    @Override
    public boolean confirm(String sourceNo, long amountFen, String bizNo) {
        if (sourceNo == null || sourceNo.isBlank() || amountFen <= 0
                || bizNo == null || bizNo.isBlank()) {
            return false;
        }
        if (!reservationService.confirm(sourceNo, amountFen, bizNo)) {
            return false;
        }
        // 用量落库用于运营看板与重启后的对账；日额度仍以 Redis 为准。
        capacityMapper.update(null, new com.pay.milipay.channel.repository.Update<SourceCapacityPO>()
                .eq("source_no", sourceNo)
                .setSql("used_today = COALESCE(used_today, 0) + " + amountFen)
                .setSql("used_month = COALESCE(used_month, 0) + " + amountFen));
        return true;
    }

    /** 号源当日有效限额（分）：有效临时提额优先，否则日限额；未配置视为不限。M01 复用。 */
    public long dailyLimit(String sourceNo) {
        SourceCapacityPO capacity = capacityMapper.selectOne(new Query<SourceCapacityPO>()
                .eq("source_no", sourceNo).last("LIMIT 1"));
        if (capacity == null) {
            return Long.MAX_VALUE;
        }
        if (capacity.tempLimit != null && capacity.tempLimit > 0
                && capacity.tempExpireAt != null && capacity.tempExpireAt.isAfter(LocalDateTime.now())) {
            return capacity.tempLimit;
        }
        return capacity.dailyLimit == null || capacity.dailyLimit <= 0
                ? Long.MAX_VALUE : capacity.dailyLimit;
    }
}
