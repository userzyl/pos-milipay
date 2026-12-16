package com.pay.milipay.govern.repository;

import com.pay.milipay.govern.repository.BaseRepository;
import com.pay.milipay.govern.repository.model.LoginLogPO;
import java.time.LocalDateTime;
import java.util.List;

/** login_log 仓储（§15.6 日志中心 LOGIN 类检索；只读，继承的写方法不得用于日志表）。 */
public interface LoginLogRepository extends BaseRepository<LoginLogPO> {

    List<LoginLogPO> search(String tenantId, String operator, String keyword, String result,
                            LocalDateTime from, LocalDateTime to, int offset, int size);

    long searchCount(String tenantId, String operator, String keyword, String result,
                     LocalDateTime from, LocalDateTime to);
}
