package com.pay.milipay.kernel.money;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 分账拆分。尾差统一由"最后一个比例接收方"承接；若没有比例接收方，则由最后一位承接。
 *
 * <p>硬不变量：各接收方金额之和恒等于总额。</p>
 */
public final class SplitAllocator {

    public record SplitShare(String receiverNo, Integer ratioBp, Long fixedFen) {
        public SplitShare {
            Objects.requireNonNull(receiverNo, "receiverNo");
            boolean hasRatio = ratioBp != null;
            boolean hasFixed = fixedFen != null;
            if (hasRatio == hasFixed) {
                throw new IllegalArgumentException("exactly one of ratioBp/fixedFen is required");
            }
            if (hasRatio && (ratioBp <= 0 || ratioBp > 10_000)) {
                throw new IllegalArgumentException("ratioBp must be within 1..10000");
            }
            if (hasFixed && fixedFen < 0) {
                throw new IllegalArgumentException("fixedFen must not be negative");
            }
        }
    }

    public record Allocation(String receiverNo, long amountFen) {
    }

    public record SplitResult(List<Allocation> allocations, long tailFen, String tailReceiverNo) {
        public SplitResult {
            allocations = List.copyOf(allocations);
        }
    }

    private SplitAllocator() {
    }

    /**
     * 按"定额 + 比例"拆分总额。比例部分先向下取整，剩余尾差统一给最后一个比例接收方，
     * 保证"各接收方之和 == 总额"；没有比例接收方时给最后一位。
     */
    public static SplitResult allocate(long totalFen, List<SplitShare> shares) {
        if (totalFen < 0) {
            throw new IllegalArgumentException("totalFen must not be negative");
        }
        Objects.requireNonNull(shares, "shares");
        if (shares.isEmpty()) {
            throw new IllegalArgumentException("shares must not be empty");
        }

        Set<String> seen = new HashSet<>();
        long fixedTotal = 0L;
        int ratioTotal = 0;
        for (SplitShare share : shares) {
            if (!seen.add(share.receiverNo())) {
                throw new IllegalArgumentException("duplicate receiver: " + share.receiverNo());
            }
            if (share.fixedFen() != null) {
                fixedTotal = Math.addExact(fixedTotal, share.fixedFen());
            } else {
                ratioTotal += share.ratioBp();
            }
        }
        if (fixedTotal > totalFen) {
            throw new IllegalArgumentException("fixed shares exceed total");
        }
        if (ratioTotal > 10_000) {
            throw new IllegalArgumentException("ratio sum must not exceed 10000");
        }

        long ratioBase = totalFen - fixedTotal;
        long[] amounts = new long[shares.size()];
        long allocatedRatio = 0L;
        int tailIndex = -1;
        for (int i = 0; i < shares.size(); i++) {
            SplitShare share = shares.get(i);
            if (share.fixedFen() != null) {
                amounts[i] = share.fixedFen();
            } else {
                long numerator = Math.multiplyExact(ratioBase, (long) share.ratioBp());
                amounts[i] = Rounding.DOWN.apply(numerator, 10_000L);
                allocatedRatio = Math.addExact(allocatedRatio, amounts[i]);
                tailIndex = i;
            }
        }
        if (tailIndex < 0) {
            tailIndex = shares.size() - 1;
        }
        long tail = Math.subtractExact(ratioBase, allocatedRatio);
        amounts[tailIndex] = Math.addExact(amounts[tailIndex], tail);

        long check = 0L;
        List<Allocation> allocations = new ArrayList<>(shares.size());
        for (int i = 0; i < shares.size(); i++) {
            check = Math.addExact(check, amounts[i]);
            allocations.add(new Allocation(shares.get(i).receiverNo(), amounts[i]));
        }
        if (check != totalFen) {
            throw new IllegalStateException("split invariant broken: " + check + " != " + totalFen);
        }
        return new SplitResult(allocations, tail, shares.get(tailIndex).receiverNo());
    }
}
