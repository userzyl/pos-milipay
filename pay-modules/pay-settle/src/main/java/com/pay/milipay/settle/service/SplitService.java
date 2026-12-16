package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.model.SplitOrderPO;
import java.util.List;

public interface SplitService {

    public record Share(String receiverNo, long amountFen, Integer ratioBp) {
    }
    public SplitOrderPO reverse(String tenantId, String splitNo, String reason);
    public List<SplitOrderPO> apply(String tenantId, String payNo, String outSplitNo, List<Share> shares);

    /**
     * T-03 分账执行/重试：先查渠道，只有渠道明确失败才用<b>同一 splitNo</b>重发；
     * 未知/处理中保持原状，绝不把未知当成功。
     */
    public SplitOrderPO retry(String tenantId, String splitNo);
}
