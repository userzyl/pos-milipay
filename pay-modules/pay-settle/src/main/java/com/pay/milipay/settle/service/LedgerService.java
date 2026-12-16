package com.pay.milipay.settle.service;

import java.time.LocalDateTime;
import java.util.List;

public interface LedgerService {

    public enum Direction { IN, OUT }

    /** 分录借贷方向；与余额方向解耦。 */
    public enum EntrySide { DEBIT, CREDIT }

    /**
     * 过账腿：账户、会计科目、方向、金额。
     *
     * <p>17T §3 三种语义：资金腿（默认，改三列余额并写流水）、仅记账腿（{@code glOnly=true}，
     * 只写分录不改余额，用于 1101/4001 等无子账的科目）、混合凭证（两类腿同时存在）。</p>
     *
     * <p>{@code direction} 只表示余额增减；{@code entrySide} 表示分录借贷，未显式指定时
     * 兼容旧口径（IN=借、OUT=贷）。</p>
     */
    public record Leg(String accountNo, String accountCode, Direction direction, long amount,
                      boolean glOnly, EntrySide entrySide) {
        /** 资金腿：必须有子账户。 */
        public Leg(String accountNo, String accountCode, Direction direction, long amount) {
            this(accountNo, accountCode, direction, amount, false, null);
        }

        /** 仅记账腿：无子账户，只落分录。 */
        public static Leg gl(String accountCode, Direction direction, long amount) {
            return new Leg(null, accountCode, direction, amount, true, null);
        }

        /** 仅记账腿，显式指定借贷方向。 */
        public static Leg gl(String accountCode, Direction direction, long amount, EntrySide side) {
            return new Leg(null, accountCode, direction, amount, true, side);
        }

        /** 未显式指定时按旧口径推导：IN=借、OUT=贷。 */
        public EntrySide resolvedEntrySide() {
            return entrySide != null ? entrySide
                    : (direction == Direction.IN ? EntrySide.DEBIT : EntrySide.CREDIT);
        }
    }
    public record PostCommand(String tenantId, String bizType, String refNo, String operator,
                              LocalDateTime occurredAt, List<Leg> legs,
                              String reasonCode, String reviewer, String mchNo) {
        /** 兼容系统内部自动过账：自动路径无调账单/复核人/商户（归 PLATFORM_UNASSIGNED）。 */
        public PostCommand(String tenantId, String bizType, String refNo, String operator,
                           LocalDateTime occurredAt, List<Leg> legs) {
            this(tenantId, bizType, refNo, operator, occurredAt, legs, null, null, null);
        }

        /** 兼容手工过账：未显式给商户号时归 PLATFORM_UNASSIGNED。 */
        public PostCommand(String tenantId, String bizType, String refNo, String operator,
                           LocalDateTime occurredAt, List<Leg> legs,
                           String reasonCode, String reviewer) {
            this(tenantId, bizType, refNo, operator, occurredAt, legs, reasonCode, reviewer, null);
        }
    }
    public record PostResult(String voucherNo, long totalFen) {
    }
    public PostResult post(PostCommand command);
    public void assertBalanceIdentity(String tenantId);
}
