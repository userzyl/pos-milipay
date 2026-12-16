package com.pay.milipay.access.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.security.TokenHash;
import com.pay.milipay.isolation.security.ViewAsStore;
import com.pay.milipay.isolation.security.TokenResult;
import com.pay.milipay.isolation.security.TokenVerifier;
import com.pay.milipay.common.api.ApiError;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.error.ErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityApi;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 管理端入口令牌闸（P1-11）。
 *
 * <p>六步校验顺序在 {@link TokenVerifier} 实现内固定；本过滤器额外处理：
 * Cookie → 内部 Bearer 的载体转换、路径族 ↔ 入口 Cookie 绑定、刷新轮换后的
 * 会话哈希校验、view-as 只读限制、审计留痕、401/403 统一信封（F15 G1/G3）。</p>
 */
@Component
@Order(3)
public class AuthGuardFilter extends OncePerRequestFilter {

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");

    /** 后端路径族 ↔ 入口：同域四端并发时只能认本族 Cookie，禁止按请求头顺序取第一枚。 */
    private static final List<PathFamilyBinding> PATH_FAMILIES = List.of(
            new PathFamilyBinding("/v1/admin/", Entry.MGMT),
            new PathFamilyBinding("/v1/partner/", Entry.PARTNER),
            new PathFamilyBinding("/v1/mch/", Entry.MCH),
            new PathFamilyBinding("/v1/dm/", Entry.DM));

    /** 四端入口；用于解析入口声明，以及枚举身份族实际携带了哪几枚 POS_*_SID。 */
    private static final List<Entry> SESSION_ENTRIES = List.of(
            Entry.MGMT, Entry.PARTNER, Entry.MCH, Entry.DM);

    /**
     * 四端前端固定 base（F10 §5.2）：op=/admin/、sp=/partner/、mch=/mch/、dm=/dm/。
     * refresh/logout 与身份族无路径族，浏览器请求的 Referer 页面路径可唯一还原调用端入口。
     */
    private static final List<PathFamilyBinding> APP_BASES = List.of(
            new PathFamilyBinding("/admin/", Entry.MGMT),
            new PathFamilyBinding("/partner/", Entry.PARTNER),
            new PathFamilyBinding("/mch/", Entry.MCH),
            new PathFamilyBinding("/dm/", Entry.DM));

    private final ObjectMapper objectMapper;
    private final TokenVerifier tokenService;
    private final Environment environment;
    private final ObjectProvider<IdentityApi> identityApiProvider;
    private final ViewAsStore viewAsState;

    public AuthGuardFilter(ObjectMapper objectMapper, TokenVerifier tokenService,
                           Environment environment, ObjectProvider<IdentityApi> identityApiProvider,
                           ViewAsStore viewAsState) {
        this.objectMapper = objectMapper;
        this.tokenService = tokenService;
        this.environment = environment;
        this.identityApiProvider = identityApiProvider;
        this.viewAsState = viewAsState;
    }

    /**
     * 待校验的令牌候选。
     *
     * @param token         明文令牌
     * @param cookieEntry   承载该令牌的 Cookie 声明的入口；Bearer 载体为 null
     * @param requiredEntry 路径族要求的入口；身份族（/v1/account、/v1/auth/*）为 null
     */
    private record TokenCandidate(String token, Entry cookieEntry, Entry requiredEntry) {
    }

    /** 路径族前缀与入口绑定。 */
    private record PathFamilyBinding(String prefix, Entry entry) {
    }

    /**
     * 调用端入口声明结果（F15 G3 / P2-1）。
     *
     * <p>{@code declared=false}：请求没有提供任何入口信息；{@code declared=true}
     * 且 {@code entry=null}：声明非法，或显式声明与 Referer 页面入口冲突。</p>
     */
    private record EntryDeclaration(boolean declared, Entry entry) {
        static final EntryDeclaration MISSING = new EntryDeclaration(false, null);
        static final EntryDeclaration INVALID = new EntryDeclaration(true, null);

        static EntryDeclaration of(Entry entry) {
            return new EntryDeclaration(true, entry);
        }

        boolean valid() {
            return entry != null;
        }
    }

    /**
     * 身份族令牌选择结果（F15 G3 / P2-1 扩展）。
     *
     * <p>多枚入口 Cookie 并存时必须收敛到声明入口；错误直接携带统一错误码，
     * 不能回退到其他入口 Cookie。</p>
     */
    private record IdentitySelection(List<TokenCandidate> candidates, ErrorCode error) {
        static IdentitySelection of(List<TokenCandidate> candidates) {
            return new IdentitySelection(candidates, null);
        }

        static IdentitySelection fail(ErrorCode error) {
            return new IdentitySelection(List.of(), error);
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean guarded = path.startsWith("/v1/account/") || path.startsWith("/v1/admin/")
                || path.startsWith("/v1/mch/") || path.startsWith("/v1/dm/")
                || path.startsWith("/v1/partner/")
                || path.equals("/v1/auth/logout") || path.equals("/v1/auth/refresh")
                || path.equals("/v1/auth/password");
        if (!guarded) {
            filterChain.doFilter(request, response);
            return;
        }
        try {
            List<TokenCandidate> candidates;
            if (cookieOnlyEntryPath(path)) {
                // 浏览器 Cookie 不按端口隔离：同一主机四个控制台会把四枚 POS_*_SID 都发给
                // 每一次 refresh/logout。该族没有路径族可推断入口，必须由调用端自报入口
                // （X-Entry 头或 entry 参数，其次沿用四端固定 base 的 Referer），
                // 只取声明入口的 Cookie；缺失/非法/冲突一律 401，禁止按顺序猜。
                if (bearer(request)) {
                    // Bearer 无法证明属于哪一端，不能用于续期/登出。
                    writeError(response, CommonErrorCode.AUTH_INVALID,
                            HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                EntryDeclaration declaration = declaredEntry(request);
                if (!declaration.declared()) {
                    writeError(response, CommonErrorCode.AUTH_DECLARATION_MISSING,
                            HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                if (!declaration.valid()) {
                    writeError(response, CommonErrorCode.AUTH_INVALID,
                            HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                String value = cookieValue(request, declaration.entry().cookieName());
                if (value == null) {
                    // 声明入口与携带 Cookie 不一致：不跨入口回退。
                    writeError(response, CommonErrorCode.AUTH_DECLARATION_MISSING,
                            HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                candidates = List.of(new TokenCandidate(value, declaration.entry(), null));
            } else if (identityPath(path)) {
                // 身份族由四端共用，路径本身不携带入口信息；浏览器同主机多端口会把
                // 四枚 Cookie 一起发来，多枚并存时同样只认调用端声明的入口。
                IdentitySelection selection = identitySelection(request);
                if (selection.error() != null) {
                    writeError(response, selection.error(), httpStatus(selection.error()));
                    return;
                }
                candidates = selection.candidates();
            } else {
                candidates = candidates(request, path);
            }
            if (candidates.isEmpty()) {
                if ("/v1/account/me".equals(path)
                        && environment.acceptsProfiles(Profiles.of("local", "dev", "test"))) {
                    // F15 G2 未确认前，仅 local/dev/test 提供 /me mock；生产必须走真令牌。
                    filterChain.doFilter(request, response);
                    return;
                }
                writeError(response, CommonErrorCode.AUTH_DECLARATION_MISSING,
                        HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            TokenResult result = null;
            TokenCandidate selected = null;
            ErrorCode failure = null;
            for (TokenCandidate candidate : candidates) {
                TokenResult verified = tokenService.validate(candidate.token());
                if (!verified.valid()) {
                    if (failure == null) {
                        failure = verified.errorCode();
                    }
                    continue;
                }
                // Cookie 名与令牌入口必须一致：POS_MGMT_SID 里放 PARTNER 令牌属于跨族使用。
                if (candidate.cookieEntry() != null
                        && !candidate.cookieEntry().name().equals(verified.claims().entry())) {
                    writeError(response, CommonErrorCode.AUTH_INVALID,
                            HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                // 路径族与令牌入口必须一致：Bearer 也不能跨族（同一漏洞的等价载体）。
                if (candidate.requiredEntry() != null
                        && !candidate.requiredEntry().name().equals(verified.claims().entry())) {
                    writeError(response, CommonErrorCode.AUTH_INVALID,
                            HttpServletResponse.SC_UNAUTHORIZED);
                    return;
                }
                result = verified;
                selected = candidate;
                break;
            }
            if (result == null) {
                ErrorCode error = failure == null ? CommonErrorCode.AUTH_DECLARATION_MISSING : failure;
                writeError(response, error, httpStatus(error));
                return;
            }
            TokenClaims claims = result.claims();
            // SEC-01：身份确定后立即建立租户上下文，供会话/权限查询和后续 MyBatis 闸四使用。
            TenantContext.set(new TenantPrincipal(claims.tenantId(), claims.spNo(),
                    claims.dataScope(), claims.entry(), claims.accountId()));
            // 令牌签名有效不代表会话仍有效：登出/踢下线/刷新轮换必须在服务端会话层再拦一次。
            // 会话哈希在刷新时轮换，旧令牌因哈希不匹配立即 401（F15 G1，不再等 30 分钟过期）。
            IdentityApi identityApi = identityApiProvider.getIfAvailable();
            if (identityApi != null && claims.sessionId() != null
                    && !identityApi.sessionActive(claims.sessionId(),
                            TokenHash.sha256(selected.token()), claims.version())) {
                writeError(response, CommonErrorCode.AUTH_INVALID, HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            if (identityApi != null) {
                // 令牌只带角色/数据域/版本；权限码按会话实时查，避免 Cookie 超 4KB。
                claims = new TokenClaims(claims.accountId(), claims.tenantId(), claims.spNo(),
                        claims.roles(), identityApi.permissionsOf(claims.tenantId(), claims.accountId()),
                        claims.dataScope(), claims.entry(), claims.mode(), claims.issuedAt(),
                        claims.expiresAt(), claims.version(), claims.sessionId(), claims.readonly(),
                        claims.pwdMustChange());
            }
            // 首登强制改密：除改密/登出外一律拒绝，避免“先用后改”。
            if (claims.pwdMustChange()
                    && !"/v1/auth/password".equals(path) && !"/v1/auth/logout".equals(path)) {
                writeError(response, CommonErrorCode.NO_PERMISSION,
                        HttpServletResponse.SC_FORBIDDEN, "首次登录必须修改密码");
                return;
            }
            SecurityContext.set(claims);
            MDC.put("tenant_id", claims.tenantId());
            MDC.put("user_id", claims.accountId());

            // 只看模式：进入后任何写方法一律 403；GET 放行但数据域按目标租户展示（后续模块实现）。
            if (viewAsState.active(claims.sessionId()) && !isReadMethod(request.getMethod())
                    && !"/v1/admin/view-as".equals(path)) {
                AUDIT.info("action=VIEW_AS_WRITE_DENIED actor={} target={} path={}",
                        claims.accountId(), viewAsState.target(claims.sessionId()), path);
                writeError(response, CommonErrorCode.READONLY_WRITE_REJECTED,
                        HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            String viewAs = request.getHeader("X-View-As");
            if (viewAs != null && !viewAs.isBlank()) {
                if (!isReadMethod(request.getMethod())) {
                    AUDIT.info("action=VIEW_AS_WRITE_DENIED actor={} target={} path={}",
                            claims.accountId(), viewAs, path);
                    writeError(response, CommonErrorCode.READONLY_WRITE_REJECTED,
                            HttpServletResponse.SC_FORBIDDEN);
                    return;
                }
                AUDIT.info("action=VIEW_AS_ENTER actor={} target={} path={}",
                        claims.accountId(), viewAs, path);
            }
            filterChain.doFilter(request, response);
        } finally {
            SecurityContext.clear();
            TenantContext.clear();
            MDC.remove("tenant_id");
            MDC.remove("user_id");
        }
    }

    /**
     * 收集本次请求允许接受的令牌载体（F15 G3）。
     *
     * <p>后端路径族只接受该族 Cookie（Bearer 需令牌入口与族一致）。身份族与
     * refresh/logout 不走固定顺序：分别由 {@link #identitySelection} 与
     * {@link #declaredEntry} 按调用端声明入口收敛，不在此列。</p>
     */
    private List<TokenCandidate> candidates(HttpServletRequest request, String path) {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring("Bearer ".length()).trim();
            if (token.isEmpty()) {
                return List.of();
            }
            return List.of(new TokenCandidate(token, null, familyEntry(path)));
        }
        Entry family = familyEntry(path);
        if (family != null) {
            String value = cookieValue(request, family.cookieName());
            return value == null ? List.of() : List.of(new TokenCandidate(value, family, family));
        }
        List<TokenCandidate> candidates = new ArrayList<>(SESSION_ENTRIES.size());
        for (Entry entry : SESSION_ENTRIES) {
            String value = cookieValue(request, entry.cookieName());
            if (value != null) {
                candidates.add(new TokenCandidate(value, entry, null));
            }
        }
        return candidates;
    }

    private Entry familyEntry(String path) {
        for (PathFamilyBinding binding : PATH_FAMILIES) {
            if (path.startsWith(binding.prefix())) {
                return binding.entry();
            }
        }
        return null;
    }

    /** refresh/logout 不属于任何路径族，只认调用端声明的入口 Cookie；Bearer 无法证明入口归属。 */
    private boolean cookieOnlyEntryPath(String path) {
        return "/v1/auth/refresh".equals(path) || "/v1/auth/logout".equals(path);
    }

    /** 身份族：/v1/account/* 与 /v1/auth/password 由四端共用，不绑定单一路径族。 */
    private boolean identityPath(String path) {
        return path.startsWith("/v1/account/") || "/v1/auth/password".equals(path);
    }

    /**
     * 身份族令牌选择（F15 G3 / P2-1 扩展）。
     *
     * <p>浏览器 Cookie 不按端口隔离：四端同主机时 /v1/account/me 会同时收到四枚
     * POS_*_SID。多枚入口 Cookie 并存时必须按声明入口只取一枚，缺失/非法/冲突
     * 一律 401，禁止按固定顺序猜。仅一枚入口 Cookie 时不存在歧义，兼容既有单
     * Cookie 客户端不强制声明；但一旦显式声明，声明必须与该 Cookie 一致。</p>
     *
     * <p>Bearer 自带入口声明，不受 Cookie 歧义影响；若同时携带入口声明则必须一致。</p>
     */
    private IdentitySelection identitySelection(HttpServletRequest request) {
        if (bearer(request)) {
            EntryDeclaration declaration = declaredEntry(request);
            if (declaration.declared() && !declaration.valid()) {
                return IdentitySelection.fail(CommonErrorCode.AUTH_INVALID);
            }
            String token = request.getHeader("Authorization").substring("Bearer ".length()).trim();
            if (token.isEmpty()) {
                return IdentitySelection.of(List.of());
            }
            return IdentitySelection.of(List.of(new TokenCandidate(token, null,
                    declaration.valid() ? declaration.entry() : null)));
        }
        List<Entry> present = presentEntryCookies(request);
        EntryDeclaration declaration = declaredEntry(request);
        if (present.size() > 1) {
            if (!declaration.declared()) {
                return IdentitySelection.fail(CommonErrorCode.AUTH_DECLARATION_MISSING);
            }
            if (!declaration.valid()) {
                return IdentitySelection.fail(CommonErrorCode.AUTH_INVALID);
            }
            String value = trimToNull(cookieValue(request, declaration.entry().cookieName()));
            if (value == null) {
                // 声明入口对应 Cookie 缺失：即使其他入口 Cookie 都在也不回退。
                return IdentitySelection.fail(CommonErrorCode.AUTH_DECLARATION_MISSING);
            }
            return IdentitySelection.of(List.of(
                    new TokenCandidate(value, declaration.entry(), null)));
        }
        if (present.isEmpty()) {
            if (declaration.declared()) {
                if (!declaration.valid()) {
                    return IdentitySelection.fail(CommonErrorCode.AUTH_INVALID);
                }
                return IdentitySelection.fail(CommonErrorCode.AUTH_DECLARATION_MISSING);
            }
            return IdentitySelection.of(List.of());
        }
        Entry only = present.get(0);
        if (declaration.declared()) {
            if (!declaration.valid()) {
                return IdentitySelection.fail(CommonErrorCode.AUTH_INVALID);
            }
            if (declaration.entry() != only) {
                // 单枚 Cookie 与声明入口不一致：声明的那枚不存在，禁止拿现有 Cookie 顶替。
                return IdentitySelection.fail(CommonErrorCode.AUTH_DECLARATION_MISSING);
            }
        }
        return IdentitySelection.of(List.of(
                new TokenCandidate(cookieValue(request, only.cookieName()), only, null)));
    }

    /** 本次请求实际携带、且值非空的入口 Cookie 集合，与 Cookie 头顺序无关。 */
    private List<Entry> presentEntryCookies(HttpServletRequest request) {
        List<Entry> present = new ArrayList<>(SESSION_ENTRIES.size());
        for (Entry entry : SESSION_ENTRIES) {
            if (trimToNull(cookieValue(request, entry.cookieName())) != null) {
                present.add(entry);
            }
        }
        return present;
    }

    /**
     * 解析 refresh/logout 的调用端入口（P2-1）。
     *
     * <p>来源优先级：{@code X-Entry} 头 / {@code entry} 参数（API、探针显式声明），
     * 其次 Referer 页面路径的四端固定 base（浏览器无需改前端）。显式声明非法，或
     * 显式声明与 Referer 指向不同入口，均视为冲突；绝不按 Cookie 头顺序猜测。</p>
     */
    private EntryDeclaration declaredEntry(HttpServletRequest request) {
        Entry declared = null;
        String header = trimToNull(request.getHeader("X-Entry"));
        if (header != null) {
            declared = entryOf(header);
            if (declared == null) {
                return EntryDeclaration.INVALID;
            }
        }
        String parameter = trimToNull(request.getParameter("entry"));
        if (parameter != null) {
            Entry fromParameter = entryOf(parameter);
            if (fromParameter == null || (declared != null && declared != fromParameter)) {
                return EntryDeclaration.INVALID;
            }
            declared = fromParameter;
        }
        Entry fromReferer = refererEntry(request.getHeader("Referer"));
        if (fromReferer != null) {
            if (declared != null && declared != fromReferer) {
                return EntryDeclaration.INVALID;
            }
            return EntryDeclaration.of(fromReferer);
        }
        return declared == null ? EntryDeclaration.MISSING : EntryDeclaration.of(declared);
    }

    private Entry entryOf(String value) {
        for (Entry entry : SESSION_ENTRIES) {
            if (entry.name().equalsIgnoreCase(value)) {
                return entry;
            }
        }
        return null;
    }

    /** 从 Referer 页面路径还原四端入口；非法 URL 或非四端 base 返回 null。 */
    private Entry refererEntry(String referer) {
        String value = trimToNull(referer);
        if (value == null) {
            return null;
        }
        try {
            String refererPath = URI.create(value).getPath();
            if (refererPath == null) {
                return null;
            }
            for (PathFamilyBinding binding : APP_BASES) {
                String prefix = binding.prefix();
                if (refererPath.startsWith(prefix)
                        || refererPath.equals(prefix.substring(0, prefix.length() - 1))) {
                    return binding.entry();
                }
            }
        } catch (IllegalArgumentException ignored) {
            // 非法 Referer 不提供入口信息，仍要求显式 X-Entry/entry。
        }
        return null;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean bearer(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        return authorization != null && authorization.startsWith("Bearer ");
    }

    private String cookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return Optional.ofNullable(cookie.getValue()).orElse("").trim();
            }
        }
        return null;
    }

    private boolean isReadMethod(String method) {
        return "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)
                || "OPTIONS".equalsIgnoreCase(method);
    }

    private int httpStatus(ErrorCode code) {
        if (code == CommonErrorCode.TENANT_SUSPENDED) {
            return HttpServletResponse.SC_FORBIDDEN;
        }
        return HttpServletResponse.SC_UNAUTHORIZED;
    }

    private void writeError(HttpServletResponse response, ErrorCode code, int status) throws IOException {
        writeError(response, code, status, code.message());
    }

    private void writeError(HttpServletResponse response, ErrorCode code, int status, String message) throws IOException {
        ApiError body = ApiError.of(code, message, TraceContext.requestId(), TraceContext.traceId());
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
