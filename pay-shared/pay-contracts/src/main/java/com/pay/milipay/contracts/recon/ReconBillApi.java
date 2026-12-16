package com.pay.milipay.contracts.recon;

import java.time.LocalDate;
import java.util.Optional;

/**
 * S08：渠道账单拉取桥接契约（对账跑批 T-11 使用）。
 *
 * <p>对账域不依赖渠道适配器实现；由能按号源装配适配器的一侧（pay-trade）
 * 实现：按渠道取首个 EFFECTIVE 号源的凭证装配适配器，调用渠道账单接口下载
 * 当日/昨日账单，返回文件名与文本内容（CSV）。</p>
 *
 * <p>返回 {@link Optional#empty()} 表示"该渠道无可用账单/未实现账单接口"
 * （如银联预留、直连未开通账单权限）；抛异常表示装配失败等真实错误——
 * 调用方按失败计入执行结果，不得把 empty 当成功。</p>
 */
public interface ReconBillApi {

    String CONTRACT_VERSION = "v1";

    record Bill(String fileName, String content) {
    }

    Optional<Bill> fetchDailyBill(String channelCode, LocalDate settleDate, String operator);
}
