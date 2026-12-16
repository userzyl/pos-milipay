package com.pay.milipay.common.export;

import java.time.LocalDateTime;

/**
 * 导出 CSV 统一治理（B6a / B6c-R2）：水印首行 + 单元格转义。
 *
 * <p>水印必须含租户与操作人（02-05 导出水印、08 §12.5「导出文件带水印」），
 * 商户交易导出与结算单下载共用本类，避免两处格式/转义规则漂移。</p>
 */
public final class CsvExport {

    private CsvExport() {
    }

    /**
     * 水印行（不含 BOM 与换行）。
     *
     * @param type     导出类型（TRADE / SETTLE ...）
     * @param tenantId 租户；为空表示平台级全量导出，输出 ALL
     * @param operator 操作人；为空输出 SYSTEM
     * @param at       生成时刻；为空取当前时间
     */
    public static String watermark(String type, String tenantId, String operator, LocalDateTime at) {
        return "# POS-MiliPay export type=" + clean(type)
                + " tenant=" + (isBlank(tenantId) ? "ALL" : clean(tenantId))
                + " operator=" + (isBlank(operator) ? "SYSTEM" : clean(operator))
                + " generated_at=" + (at == null ? LocalDateTime.now() : at);
    }

    /**
     * CSV 单元格转义。除 RFC 4180 的逗号/引号/换行外，还处理公式注入（B6A-P2-2）：
     * 以 {@code = + @}（以及制表/回车）开头的文本会被 Excel/WPS 当作公式执行，统一加 {@code '}
     * 前缀使其按文本显示；{@code -} 开头仅在不是合法数字时才加前缀，避免把退款负数金额转成文本。
     */
    public static String escape(Object value) {
        String text = value == null ? "" : value.toString();
        if (isFormula(text)) {
            text = "'" + text;
        }
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return '"' + text.replace("\"", "\"\"") + '"';
        }
        return text;
    }

    private static boolean isFormula(String text) {
        if (text.isEmpty()) {
            return false;
        }
        char first = text.charAt(0);
        if (first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r') {
            return true;
        }
        if (first == '-') {
            return !text.matches("-\\d+(\\.\\d+)?");
        }
        return false;
    }

    /** 水印字段不允许换行，否则会截断首行结构。 */
    private static String clean(String value) {
        return value == null ? "" : value.replace('\r', ' ').replace('\n', ' ');
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
