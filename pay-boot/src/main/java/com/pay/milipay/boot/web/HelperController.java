package com.pay.milipay.boot.web;

import com.pay.milipay.access.domain.SignatureCanonicalizer;
import com.pay.milipay.access.web.OpenApiSignatureFilter;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 开放 API 辅助入口（02/12 §11）。
 *
 * <p>`GET /v1/helper/ping` 免签；其余接口均需应用签名，由接入层过滤器校验。
 * `sign/verify`、`callback/test` 仅沙箱开放，生产返回明确“不支持”。
 * 本类不读取、不回显 app_secret。</p>
 */
@RestController
public class HelperController {

    private final ObjectProvider<AppCredentialApi> credentialProvider;
    private final Environment environment;

    public HelperController(ObjectProvider<AppCredentialApi> credentialProvider, Environment environment) {
        this.credentialProvider = credentialProvider;
        this.environment = environment;
    }

    /** 免签探活：只证明网络可达，不返回应用信息。 */
    @GetMapping("/v1/helper/ping")
    public Result<Map<String, String>> ping() {
        return Result.ok(Map.of("status", "pong"),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 验签探活：过滤器已校验签名；返回应用与当前密钥标识。 */
    @PostMapping("/v1/helper/ping")
    public Result<Map<String, String>> signedPing(HttpServletRequest request) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("status", "pong");
        data.put("app_id", stringAttr(request, OpenApiSignatureFilter.ATTR_APP_ID));
        data.put("key_id", stringAttr(request, OpenApiSignatureFilter.ATTR_KEY_ID));
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * 签名自测（沙箱）：用请求方提供的字段重算待签串并验签。
     * 只返回规范化串与布尔结果，绝不回显密钥。
     */
    @PostMapping("/v1/helper/sign/verify")
    public Result<Map<String, Object>> signVerify(@RequestBody SignVerifyRequest body,
                                                  HttpServletRequest request) {
        requireSandbox();
        if (body == null || body.timestamp() == null || body.nonce() == null || body.method() == null
                || body.path() == null || body.signature() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String appId = stringAttr(request, OpenApiSignatureFilter.ATTR_APP_ID);
        AppCredentialApi credentials = credentialProvider.getIfAvailable();
        if (appId == null || credentials == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        String canonical = SignatureCanonicalizer.requestCanonical(appId, body.timestamp(), body.nonce(),
                body.method(), body.path(), body.body() == null
                        ? new byte[0] : body.body().getBytes(StandardCharsets.UTF_8));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("canonical", canonical);
        data.put("valid", credentials.verify(appId, canonical, body.signature()));
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * 沙箱回调测试依赖 P2-09 通知投递与 P2-07 交易事件，当前不伪造投递；
     * 明确返回能力未开通，避免商户误以为已触发真实回调。
     */
    @PostMapping("/v1/helper/callback/test")
    public Result<Void> callbackTest() {
        requireSandbox();
        throw new BizException(CommonErrorCode.CAPABILITY_NOT_ENABLED,
                "回调测试依赖通知投递（P2-09），当前未实现");
    }

    /**
     * 金额试算依赖费率版本与号源成本查询契约（P2-07），
     * 在费率快照可用前不返回猜测金额，避免“试算与实际扣费不一致”。
     */
    @PostMapping("/v1/helper/fee/estimate")
    public Result<Void> feeEstimate() {
        throw new BizException(CommonErrorCode.CAPABILITY_NOT_ENABLED,
                "金额试算依赖费率快照查询（P2-07），当前未实现");
    }

    private void requireSandbox() {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            throw new BizException(CommonErrorCode.CAPABILITY_NOT_ENABLED, "生产环境不支持沙箱调试接口");
        }
    }

    private static String stringAttr(HttpServletRequest request, String name) {
        Object value = request.getAttribute(name);
        return value == null ? "" : value.toString();
    }

    public record SignVerifyRequest(String timestamp, String nonce, String method, String path,
                                    String body, String signature) {
    }
}
