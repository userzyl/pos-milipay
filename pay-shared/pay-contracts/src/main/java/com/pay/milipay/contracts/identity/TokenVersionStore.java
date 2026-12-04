package com.pay.milipay.contracts.identity;

/**
 * 令牌版本号存储。改密/停用/降权时 +1，使历史令牌立即失效（02/06 §3.3）。
 */
public interface TokenVersionStore {

    int currentVersion(String accountId);
}
