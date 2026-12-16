package com.pay.milipay.trade.controller.dto;

import com.pay.milipay.common.toolkit.OpenApiAttributes;
import com.pay.milipay.common.toolkit.SignatureCanonicalizer;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

public record SignVerifyRequest(String timestamp, String nonce, String method, String path,
                                String body, String signature) {
}
