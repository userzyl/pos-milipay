package com.pay.milipay.kernel.money;

/**
 * 费率试算：输入金额（分）与费率快照（bp），输出手续费与净额。
 *
 * <p>纯函数，不读配置、不查库、不打日志。费率以调用方传入的快照为准，保证历史单可重算。</p>
 */
public final class FeeCalculator {

    public record FeeRequest(long amountFen, int rateBp, Long minFeeFen, Long maxFeeFen, Rounding rounding) {
        public FeeRequest {
            if (amountFen <= 0) {
                throw new IllegalArgumentException("amountFen must be positive");
            }
            if (rateBp < 0 || rateBp > 10_000) {
                throw new IllegalArgumentException("rateBp must be within 0..10000");
            }
            if (rounding == null) {
                throw new IllegalArgumentException("rounding is required");
            }
            if (minFeeFen != null && minFeeFen < 0) {
                throw new IllegalArgumentException("minFeeFen must not be negative");
            }
            if (maxFeeFen != null && maxFeeFen < 0) {
                throw new IllegalArgumentException("maxFeeFen must not be negative");
            }
            if (minFeeFen != null && maxFeeFen != null && minFeeFen > maxFeeFen) {
                throw new IllegalArgumentException("minFeeFen must not exceed maxFeeFen");
            }
        }
    }

    public record FeeResult(long feeFen, long netFen, boolean hitCap, boolean hitFloor) {
    }

    private FeeCalculator() {
    }

    /**
     * 按费率快照算费：先四舍五入，再依次应用封顶/保底。
     * 封顶与保底在舍入后生效，避免"先封顶再舍入"产生第二种结果；手续费必须小于本金，否则拒绝。
     */
    public static FeeResult calculate(FeeRequest request) {
        long numerator = Math.multiplyExact(request.amountFen(), (long) request.rateBp());
        long fee = request.rounding().apply(numerator, 10_000L);

        boolean hitCap = false;
        boolean hitFloor = false;
        if (request.maxFeeFen() != null && fee > request.maxFeeFen()) {
            fee = request.maxFeeFen();
            hitCap = true;
        }
        if (request.minFeeFen() != null && fee < request.minFeeFen()) {
            fee = request.minFeeFen();
            hitFloor = true;
        }
        if (fee >= request.amountFen()) {
            throw new IllegalArgumentException("fee must be less than amount");
        }
        return new FeeResult(fee, request.amountFen() - fee, hitCap, hitFloor);
    }
}
