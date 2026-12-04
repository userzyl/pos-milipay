package com.pay.milipay.boot.web;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.trace.TraceContext;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开放 API 唯一免签探活入口（02/12 §11）。
 */
@RestController
public class HelperController {

    @GetMapping("/v1/helper/ping")
    public Result<Map<String, String>> ping() {
        return Result.ok(Map.of("status", "pong"),
                TraceContext.requestId(), TraceContext.traceId());
    }
}
