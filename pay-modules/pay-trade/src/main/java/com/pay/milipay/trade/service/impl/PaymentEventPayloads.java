package com.pay.milipay.trade.service.impl;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 支付事件体（outbox payload）统一编码。
 *
 * <p>字段口径固定为 snake_case，并带 schema_version；账务入账（PAY_IN）依赖
 * tenant_id / mch_no / pay_no / paid_amount / mch_fee 五项，改动须同步消费方。</p>
 */
final class PaymentEventPayloads {

    static final String SCHEMA_VERSION = "1.0";

    private PaymentEventPayloads() {
    }

    static String of(String payNo, String tenantId, String mchNo, String status,
                     long paidAmount, long mchFee, String channelCode, LocalDateTime paidAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("schema_version", SCHEMA_VERSION);
        payload.put("pay_no", payNo);
        payload.put("tenant_id", tenantId);
        payload.put("mch_no", mchNo);
        payload.put("status", status);
        payload.put("paid_amount", paidAmount);
        payload.put("mch_fee", mchFee);
        payload.put("channel_code", channelCode);
        payload.put("paid_at", paidAt == null ? null : paidAt.toString());
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : payload.entrySet()) {
            if (!first) {
                json.append(',');
            }
            first = false;
            json.append('"').append(entry.getKey()).append("\":");
            Object value = entry.getValue();
            if (value == null) {
                json.append("null");
            } else if (value instanceof Number) {
                json.append(value);
            } else {
                json.append('"').append(escape(value.toString())).append('"');
            }
        }
        return json.append('}').toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
