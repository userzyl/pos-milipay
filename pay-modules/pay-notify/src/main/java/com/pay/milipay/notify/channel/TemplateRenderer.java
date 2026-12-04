package com.pay.milipay.notify.channel;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import java.util.Map;

/** 通知模板渲染（P2-09）。缺参直接拒绝，不发送半成品内容。 */
public final class TemplateRenderer {

    private TemplateRenderer() {
    }

    public static String render(String template, Map<String, String> params) {
        if (template == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "模板不存在");
        }
        String out = template;
        int start;
        while ((start = out.indexOf("${")) >= 0) {
            int end = out.indexOf('}', start);
            if (end < 0) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "模板占位符不完整");
            }
            String key = out.substring(start + 2, end);
            String value = params == null ? null : params.get(key);
            if (value == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "模板缺参: " + key);
            }
            out = out.substring(0, start) + value + out.substring(end + 1);
        }
        return out;
    }
}
