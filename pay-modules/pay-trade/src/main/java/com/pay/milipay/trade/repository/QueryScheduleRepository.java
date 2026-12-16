package com.pay.milipay.trade.repository;

import com.pay.milipay.trade.repository.model.QuerySchedulePO;
import java.time.LocalDateTime;

public interface QueryScheduleRepository extends BaseRepository<QuerySchedulePO> {

    QuerySchedulePO selectByPayNo(String tenantId, String payNo);

    int advance(String tenantId, String payNo, int stage, LocalDateTime nextQueryAt,
                int exhausted);
}
