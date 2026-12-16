package com.pay.milipay.merchant.service;

/**
 * 应用绑定（§6.7）：应用标识全局唯一，一应用只绑一商户；解绑前查在途。
 */
public interface AppBindingService {

    record BindCommand(String tenantId, String mchNo, String appId, String appName,
                       String notifyUrl, String ipWhitelist, String sceneCodes, String operator) {
    }

    record BindView(String appId, String tenantId, String mchNo, String appName, String status,
                    String message) {
    }

    BindView bind(BindCommand command);

    BindView unbind(String tenantId, String mchNo, String appId, String operator);
}
