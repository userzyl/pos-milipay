package com.pay.milipay.boot.security;

/**
 * 令牌版本号存储。改密/停用/降权时 +1，使历史令牌立即失效（02/06 §3.3）。
 * P2-01 由 user_session / sys_user 表实现；当前为进程内骨架。
 */
public interface TokenVersionStore {

    int currentVersion(String accountId);
}
