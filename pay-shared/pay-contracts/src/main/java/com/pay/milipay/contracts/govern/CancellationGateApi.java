package com.pay.milipay.contracts.govern;

import java.util.List;

/**
 * 注销六闸求值契约（§5.5.6 L1661-1672 / P0-14 / P0-22）。
 *
 * <p>六闸必须由治理域跨域查库求值，不能由调用方在请求体里传 passed——传 true 即通过
 * 等于没有闸门。任何一域 API 未装配或查询异常都按<b>不通过</b>处理（fail-closed），
 * 并在 note 写明原因，绝不默认放行。</p>
 */
public interface CancellationGateApi {

    String CONTRACT_VERSION = "v1";

    /** 主体类型：MCH / DM / SP / TENANT。 */
    String SUBJECT_MCH = "MCH";
    String SUBJECT_DM = "DM";
    String SUBJECT_SP = "SP";
    String SUBJECT_TENANT = "TENANT";

    /**
     * 单闸结论。
     *
     * @param gate   闸门序号（1–6，与 §5.5.6 表格一一对应）
     * @param label  闸门名称
     * @param passed 是否通过
     * @param items  未结项清单（单号 + 金额 + 归属人），用于"列出清单与归属人"
     * @param note   不通过时的处置说明
     */
    record GateVerdict(int gate, String label, boolean passed, List<String> items, String note) {

        public GateVerdict {
            items = items == null ? List.of() : List.copyOf(items);
        }
    }

    /**
     * 六闸整体结论。
     *
     * @param allowed 六闸是否全过
     * @param summary 不通过项的中文摘要（含未结清单与归属人），可直接作为错误信息
     * @param gates   按 1–6 归一的逐闸结论
     */
    record Verdict(boolean allowed, String summary, List<GateVerdict> gates) {

        public Verdict {
            gates = gates == null ? List.of() : List.copyOf(gates);
        }
    }

    /**
     * 求值六闸。
     *
     * @param subjectType MCH / DM / SP / TENANT
     * @param tenantId    主体所属租户
     * @param subjectNo   主体编号（商户号 / 服务商号 / 租户号）
     * @return 逐闸结论；不得返回 null，也不得因某一域故障而放行
     */
    Verdict evaluate(String subjectType, String tenantId, String subjectNo);
}
