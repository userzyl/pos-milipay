package com.pay.milipay.identity.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.identity.service.MenuConfigService;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前登录人的有效菜单（§3.9、§18.1）。
 *
 * <p>取不到租户或角色时返回 403，不返回空列表冒充"没有权限"：空列表会让前端
 * 误以为菜单配置成功且确实为空，而 403 才能触发静态注册表兜底。</p>
 */
@RestController
@RequestMapping("/v1/auth")
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class AuthMenuController {

    private final MenuConfigService service;

    public AuthMenuController(MenuConfigService service) {
        this.service = service;
    }

    @GetMapping("/menus")
    public Result<List<Map<String, Object>>> menus() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.tenantId() == null || claims.tenantId().isBlank()
                || claims.roles().isEmpty()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "取不到租户或角色，拒绝返回菜单");
        }
        return Result.ok(service.effectiveTree(claims.tenantId(), claims.roles(),
                claims.permissions()), TraceContext.requestId(), TraceContext.traceId());
    }
}
