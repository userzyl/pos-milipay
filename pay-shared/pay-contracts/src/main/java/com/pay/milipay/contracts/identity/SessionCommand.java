package com.pay.milipay.contracts.identity;

import java.time.Instant;

/**
 * 服务端会话登记入参。只存令牌哈希，不存明文令牌。
 */
public record SessionCommand(String sessionId, String tenantId, String userNo, String entry,
                             String tokenHash, Instant issuedAt, Instant expireAt,
                             int tokenVersion) {
}
