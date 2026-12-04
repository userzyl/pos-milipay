package com.pay.milipay.contracts.notify;

/**
 * 通知投递契约。只出不进，任何模块不得同步依赖通知成功。
 */
public interface NotifyApi {
    String CONTRACT_VERSION = "v1";
}
