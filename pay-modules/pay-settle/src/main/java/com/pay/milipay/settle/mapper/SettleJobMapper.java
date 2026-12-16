package com.pay.milipay.settle.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 资金类定时任务（T-01～T-07、T-09、T-10）的只读扫描 SQL。
 *
 * <p>口径：SQL 全部写在 {@code mapper/settle/SettleJobMapper.xml}；执行器只做编排与
 * 单条失败隔离，不在 Java 里拼条件。资金动作（生成/冻结/发放）一律委托
 * {@code SettleService}/{@code PayoutService}/{@code ProfitService}，本 Mapper 不改余额。</p>
 */
@Mapper
public interface SettleJobMapper {

    /** 账期内有分录的 (租户, 商户) 作用域；结算派生的输入边界。 */
    List<Map<String, Object>> selectSettleScopes(@Param("start") LocalDateTime start,
                                                 @Param("end") LocalDateTime end);

    /** 待复核提醒：CALCULATED 超过阈值的结算单（只提醒，不自动确认）。 */
    List<Map<String, Object>> selectReviewDueSettles(@Param("before") LocalDateTime before,
                                                     @Param("limit") int limit);

    /** 待复核提醒：DRAFT/REVIEWED 超过阈值的划付单（不自动提交、不放款）。 */
    List<Map<String, Object>> selectPayoutPending(@Param("before") LocalDateTime before,
                                                   @Param("limit") int limit);

    /** 已确认但尚未生成划付单的结算单（只提醒，不自动创建划付）。 */
    List<Map<String, Object>> selectSettleConfirmedWithoutPayout(@Param("limit") int limit);

    /** 已确认但还没有分润账单的分润单（用于生成待发账单，不动资金）。 */
    List<Map<String, Object>> selectProfitConfirmedWithoutBill(@Param("limit") int limit);

    /** 待发放的分润账单（只提醒，禁止自动 markPaid 伪造发放）。 */
    List<Map<String, Object>> selectProfitBillPending(@Param("before") LocalDateTime before,
                                                      @Param("limit") int limit);

    /** 账户恒等式不成立的账户：balance ≠ available + frozen + in_transit。 */
    List<Map<String, Object>> selectUnbalancedAccounts(@Param("limit") int limit);

    /** 账期内可重新核对的结算单（T-04 逐单重算派生金额）。 */
    List<Map<String, Object>> selectSettleOrdersForCheck(@Param("period") String period,
                                                         @Param("limit") int limit);

    /** 保证金流水推导余额与最新 balance_after 不一致的 (租户, 服务商)。 */
    List<Map<String, Object>> selectGuaranteeFlowMismatch(@Param("limit") int limit);

    /** 需要重试/收敛的分账单：FAILED 或长期 PROCESSING。 */
    List<Map<String, Object>> selectSplitRetryable(@Param("before") LocalDateTime before,
                                                    @Param("limit") int limit);
}
