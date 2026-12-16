package com.pay.milipay.contracts.dict;

/**
 * S10 / §11.6：单据展示状态映射（纯函数，无 Spring 依赖）。
 *
 * <p><b>只用于"给人看的页面 VO"</b>：不得进入对账文件、导出 CSV、开放 API、
 * 日志与报表；后端 {@code status} 取值集合不因展示而扩充（裁决 2）。</p>
 */
public final class BillStatusDisplay {

    /** 展示词 + 分组（待支付/处理中/成功/失败/人工）。 */
    public record Display(String label, String group) {
    }

    private static final Display PENDING = new Display("待支付", "PENDING");
    private static final Display PROCESSING = new Display("处理中", "PROCESSING");
    private static final Display SUCCESS = new Display("成功", "SUCCESS");
    private static final Display FAILED = new Display("失败", "FAILED");
    private static final Display MANUAL = new Display("人工", "MANUAL");

    private BillStatusDisplay() {
    }

    /** 支付单：INIT / PAYING（channel_status != UNKNOWN）/ PAYING+UNKNOWN / SUCCESS / FAILED / CLOSED / 部分退款 / 已退款。 */
    public static Display payment(String status, String channelStatus) {
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "INIT" -> PENDING;
            case "PAYING" -> "UNKNOWN".equalsIgnoreCase(channelStatus)
                    ? new Display("未知", "PROCESSING") : PROCESSING;
            case "SUCCESS" -> SUCCESS;
            case "FAILED" -> FAILED;
            case "CLOSED" -> new Display("已关闭", "FAILED");
            case "PARTIAL_REFUNDED" -> new Display("部分退款", "SUCCESS");
            case "REFUNDED" -> new Display("已退款", "SUCCESS");
            default -> new Display(status, "PROCESSING");
        };
    }

    /** 退款单：manual_required 优先级最高。 */
    public static Display refund(String status, boolean manualRequired) {
        if (manualRequired) {
            return MANUAL;
        }
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "APPLYING", "APPROVING" -> new Display("受理中", "PENDING");
            case "APPROVED", "FROZEN", "PROCESSING" -> new Display("退款中", "PROCESSING");
            case "SUCCESS" -> SUCCESS;
            case "FAILED" -> FAILED;
            case "UNKNOWN" -> new Display("未知", "PROCESSING");
            default -> new Display(status, "PROCESSING");
        };
    }

    /** 分账单：回退中/回退失败由 F02 两列表达，不新增 status 取值。 */
    public static Display distributionDisplay(String status, boolean reversePending,
                                String reverseChannelStatus) {
        if ("SUCCESS".equals(status) && reversePending) {
            return "FAILED".equalsIgnoreCase(reverseChannelStatus)
                    ? new Display("回退失败", "FAILED") : new Display("回退中", "PROCESSING");
        }
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "PENDING" -> new Display("待分账", "PENDING");
            case "PROCESSING" -> new Display("分账中", "PROCESSING");
            case "PARTIAL_SUCCESS" -> new Display("部分成功", "SUCCESS");
            case "SUCCESS" -> SUCCESS;
            case "FAILED" -> FAILED;
            case "REVERSED" -> new Display("已回退", "SUCCESS");
            default -> new Display(status, "PROCESSING");
        };
    }

    /** 结算单：现有状态值；"退票"由 S07 的 failure_type=RETURNED 表达。 */
    public static Display settle(String status) {
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "PENDING" -> new Display("待复核", "PENDING");
            case "CONFIRMED" -> new Display("已复核", "PROCESSING");
            case "PAYING" -> new Display("划付中", "PROCESSING");
            case "PAID", "SUCCESS" -> new Display("已到账", "SUCCESS");
            case "FAILED" -> new Display("划付失败", "FAILED");
            default -> new Display(status, "PROCESSING");
        };
    }

    /** 分润单：存量 BALANCE 为冻结待处理。 */
    public static Display profit(String status, String payChannel) {
        if ("PENDING".equals(status) && "BALANCE".equalsIgnoreCase(payChannel)) {
            return new Display("冻结待处理", "MANUAL");
        }
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "PENDING" -> new Display("待发放", "PENDING");
            case "PAID" -> new Display("已发放", "SUCCESS");
            case "REVERSED" -> new Display("已冲减", "SUCCESS");
            default -> new Display(status, "PROCESSING");
        };
    }

    /** 进件申请：平台九态。 */
    public static Display applyment(String reportStatus) {
        if (reportStatus == null) {
            return new Display("未提交", "PENDING");
        }
        return switch (reportStatus) {
            case "UNSUBMITTED", "SUBMITTED" -> new Display("未提交", "PENDING");
            case "CHECKING" -> new Display("校验中", "PROCESSING");
            case "ACCOUNT_NEED_VERIFY" -> new Display("待验证", "PROCESSING");
            case "NEED_SIGN" -> new Display("待签约", "PROCESSING");
            case "AUDITING", "REPORTING" -> new Display("审核中", "PROCESSING");
            case "ACTIVE" -> new Display("已开通", "SUCCESS");
            case "REJECTED" -> new Display("驳回", "FAILED");
            case "FROZEN" -> new Display("已冻结", "MANUAL");
            case "CANCELED" -> new Display("已作废", "FAILED");
            default -> new Display(reportStatus, "PROCESSING");
        };
    }

    /**
     * 划付指令：S07 的"退票"用 failure_type=RETURNED 表达，不新增状态值。
     * P1-16：退票且 manual_required=1 时展示"退票·待人工处理"（MANUAL 组）。
     */
    public static Display payout(String status, String failureType, boolean manualRequired) {
        if ("RETURNED".equalsIgnoreCase(failureType)) {
            return manualRequired
                    ? new Display("退票·待人工处理", "MANUAL")
                    : new Display("退票", "FAILED");
        }
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "DRAFT" -> new Display("待复核", "PENDING");
            case "REVIEWED" -> new Display("已复核", "PROCESSING");
            case "SUBMITTED" -> new Display("执行中", "PROCESSING");
            case "PAID", "SUCCESS" -> SUCCESS;
            case "REJECTED", "FAILED" -> FAILED;
            default -> new Display(status, "PROCESSING");
        };
    }

    /** 兼容旧调用：未提供 manual_required 时按否处理。 */
    public static Display payout(String status, String failureType) {
        return payout(status, failureType, false);
    }

    /** 调账单（S08）：PENDING/REVIEWED/EXECUTED。 */
    public static Display adjust(String status) {
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "PENDING" -> new Display("待复核", "PENDING");
            case "REVIEWED" -> new Display("已复核", "PROCESSING");
            case "EXECUTED" -> new Display("已执行", "SUCCESS");
            case "REJECTED", "FAILED" -> FAILED;
            default -> new Display(status, "PROCESSING");
        };
    }

    /** 争议单（S08 落地时按此映射）。 */
    public static Display dispute(String status) {
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "PENDING", "EVIDENCE_PENDING" -> new Display("待举证", "PENDING");
            case "EVIDENCING" -> new Display("举证中", "PROCESSING");
            case "WON" -> new Display("胜诉", "SUCCESS");
            case "LOST" -> new Display("败诉", "FAILED");
            case "CHARGED" -> new Display("已扣款", "FAILED");
            default -> new Display(status, "PROCESSING");
        };
    }

    /**
     * 提现单（V105 / §10.4）：状态值对齐 payout_order（DRAFT/REVIEWED/SUBMITTED/PAID/REJECTED，
     * 裁决 2 不新增取值）；manual_required=1（重试耗尽转人工）展示"待人工处理"（MANUAL 组）。
     */
    public static Display withdraw(String status, boolean manualRequired) {
        if (manualRequired) {
            return new Display("待人工处理", "MANUAL");
        }
        if (status == null) {
            return new Display("未知", "PROCESSING");
        }
        return switch (status) {
            case "DRAFT" -> new Display("待复核", "PENDING");
            case "REVIEWED" -> new Display("已复核", "PROCESSING");
            case "SUBMITTED" -> new Display("提现中", "PROCESSING");
            case "PAID", "SUCCESS" -> SUCCESS;
            case "REJECTED", "FAILED" -> FAILED;
            default -> new Display(status, "PROCESSING");
        };
    }
}
