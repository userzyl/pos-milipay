package com.pay.milipay.settle.controller.dto;

import java.util.List;

/** FIN-07：分润链计算请求。 */
public record ProfitChainRequest(String tenantId, String period, String spNo,
                                 Long serviceProviderEntitlementFen, String ruleVersion,
                                 List<Share> shares) {

    public record Share(Integer level, Integer rateBp, Long baseAmountFen) {
    }
}
