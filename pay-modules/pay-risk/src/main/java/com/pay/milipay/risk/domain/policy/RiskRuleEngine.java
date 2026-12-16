package com.pay.milipay.risk.domain.policy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.risk.RiskApi.Hit;
import com.pay.milipay.contracts.risk.RiskApi.RiskDecision;
import com.pay.milipay.contracts.risk.RiskApi.RiskRequest;
import com.pay.milipay.risk.domain.support.RiskHash;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 风控规则与名单判定核心（纯计算，不访问数据库）。
 *
 * <p>判定顺序（01/19 §4）：先合并全部命中，再按“白名单 > 黑名单 > 人工复核 > 放行”定结论。
 * 任一无效规则按 REVIEW 处理（fail-closed），不因配置写错而静默放行。</p>
 *
 * <p>规则条件 JSON 约定：{@code {"op":"GT|GTE|LT|LTE|EQ|NE|BETWEEN|IN","value":...,"value2":...}}；
 * 数值维度（AMOUNT/FREQ/TIME）按数字比较，REGION/IP/DEVICE 按字符串精确比较，
 * BETWEEN 在 min>max 时按环绕区间处理（用于 22:00–06:00 这类跨零点时段）。</p>
 */
public class RiskRuleEngine {

    private static final Logger log = LoggerFactory.getLogger(RiskRuleEngine.class);

    /** 规则六维（01/19 §2），发布时校验；判定时未知维度走 REVIEW 兜底。 */
    public static final Set<String> DIMENSIONS =
            Set.of("AMOUNT", "FREQ", "REGION", "IP", "DEVICE", "TIME");
    /** 规则动作三值（01/19 §4）。 */
    public static final Set<String> ACTIONS = Set.of("PASS", "REVIEW", "BLOCK");
    private static final Set<String> LIST_TYPES = Set.of("BLACK", "WHITE", "WATCH");

    private final ObjectMapper objectMapper;

    public RiskRuleEngine(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** 规则视图：只携带判定所需字段，避免引擎依赖持久化对象。 */
    public record RuleView(String ruleNo, String ruleVersion, String dimension, String conditionJson,
                           String action, Integer priority, LocalDateTime effectiveFrom, String status) {
    }

    /** 名单视图：对象值已哈希，范围可为 PLATFORM 或 TENANT。 */
    public record ListView(String listNo, String listType, String objectType, String objectHash,
                           String scope, String tenantId, LocalDateTime effectiveFrom,
                           LocalDateTime expireAt, String status) {
    }

    /** 判定输出。hits 含全部命中（含被白名单豁免项）。 */
    public record Evaluation(String decision, List<Hit> hits) {
    }

    /**
     * 执行判定。
     *
     * @param request 请求；tenantId 为空时直接拒绝（无法确定作用域）
     * @param rules   已加载规则（引擎再按状态/生效时间过滤）
     * @param lists   已加载名单
     * @param now     判定时刻，便于测试与幂等复算
     * @return 结论与命中明细，永不为 null
     */
    public Evaluation evaluate(RiskRequest request, List<RuleView> rules, List<ListView> lists,
                               LocalDateTime now) {
        if (request == null || request.tenantId() == null || request.tenantId().isBlank()) {
            return new Evaluation(RiskApi.DECISION_REJECT, List.of());
        }
        List<Hit> hits = new ArrayList<>();
        boolean white = false;
        boolean black = false;
        boolean watch = false;

        for (ListView list : safe(lists)) {
            if (!activeList(list, request.tenantId(), now)) {
                continue;
            }
            if (!listMatches(list, request)) {
                continue;
            }
            String type = upper(list.listType());
            String action = switch (type) {
                case "WHITE" -> "PASS";
                case "BLACK" -> "BLOCK";
                case "WATCH" -> "REVIEW";
                default -> null;
            };
            if (action == null) {
                // 名单类型写错不能当作未命中，按人工复核兜底
                action = "REVIEW";
                watch = true;
            }
            hits.add(new Hit(list.listNo(), com.pay.milipay.contracts.risk.RiskApi.LIST_VERSION,
                    action, list.objectType() + ":" + mask(list.objectHash()), "LIST"));
            if ("PASS".equals(action)) {
                white = true;
            } else if ("BLOCK".equals(action)) {
                black = true;
            } else {
                watch = true;
            }
        }

        List<RuleView> activeRules = safe(rules).stream()
                .filter(rule -> ruleActive(rule, now))
                .sorted(Comparator.comparing((RuleView r) -> r.priority() == null ? 100 : r.priority())
                        .thenComparing(RuleView::ruleNo))
                .toList();

        for (RuleView rule : activeRules) {
            ConditionResult result = match(rule, request, now);
            if (result == ConditionResult.INVALID) {
                // 配置错误按最严处理：转人工并留下可追溯命中
                hits.add(new Hit(rule.ruleNo(), rule.ruleVersion(), "REVIEW", "INVALID_RULE", "RULE"));
                watch = true;
                continue;
            }
            if (result == ConditionResult.MISS) {
                continue;
            }
            String action = upper(rule.action());
            if (!ACTIONS.contains(action)) {
                action = "REVIEW";
            }
            hits.add(new Hit(rule.ruleNo(), rule.ruleVersion(), action, describe(rule, request), "RULE"));
            if ("BLOCK".equals(action)) {
                black = true;
            } else if ("REVIEW".equals(action)) {
                watch = true;
            }
        }

        // 白名单优先级最高，但命中明细全部保留，保证豁免也留痕（R8.6-12）
        if (white) {
            return new Evaluation(RiskApi.DECISION_PASS, hits);
        }
        if (black) {
            return new Evaluation(RiskApi.DECISION_REJECT, hits);
        }
        if (watch) {
            return new Evaluation(RiskApi.DECISION_REVIEW, hits);
        }
        return new Evaluation(RiskApi.DECISION_PASS, hits);
    }

    private boolean ruleActive(RuleView rule, LocalDateTime now) {
        // 维度不在此处过滤：未知维度交给 match() 返回 INVALID，按 REVIEW 兜底而不是静默忽略
        return rule != null
                && "EFFECTIVE".equals(upper(rule.status()))
                && rule.effectiveFrom() != null
                && !rule.effectiveFrom().isAfter(now);
    }

    private boolean activeList(ListView list, String tenantId, LocalDateTime now) {
        if (list == null || !"ACTIVE".equals(upper(list.status())) || list.objectHash() == null) {
            return false;
        }
        if (!LIST_TYPES.contains(upper(list.listType()))) {
            return false;
        }
        if (list.effectiveFrom() != null && list.effectiveFrom().isAfter(now)) {
            return false;
        }
        if (list.expireAt() != null && !list.expireAt().isAfter(now)) {
            return false;
        }
        String scope = upper(list.scope());
        if ("PLATFORM".equals(scope)) {
            return true;
        }
        return "TENANT".equals(scope) && tenantId.equals(list.tenantId());
    }

    /**
     * 名单对象值匹配：MCH 用商户号摘要，IP/DEVICE 用请求携带的摘要，USER/CARD 无请求字段则不匹配。
     * 摘要比对避免名单表出现明文，也避免大小写/格式差异造成漏拦。
     */
    private boolean listMatches(ListView list, RiskRequest request) {
        String hash = switch (upper(list.objectType())) {
            case "MCH" -> RiskHash.sha256Hex(request.mchNo());
            case "IP" -> request.ipHash();
            case "DEVICE" -> request.deviceHash();
            default -> null;
        };
        return hash != null && hash.equalsIgnoreCase(list.objectHash());
    }

    private enum ConditionResult { HIT, MISS, INVALID }

    private ConditionResult match(RuleView rule, RiskRequest request, LocalDateTime now) {
        JsonNode condition;
        try {
            condition = objectMapper.readTree(rule.conditionJson());
        } catch (Exception e) {
            log.warn("risk rule {} condition unparsable", rule.ruleNo());
            return ConditionResult.INVALID;
        }
        if (condition == null || !condition.isObject()) {
            return ConditionResult.INVALID;
        }
        String op = upper(condition.path("op").asText(null));
        if (op == null) {
            return ConditionResult.INVALID;
        }
        String dimension = upper(rule.dimension());
        return switch (dimension) {
            case "AMOUNT" -> compareNumber(op, condition, request.amountFen(),
                    condition.path("value").asDouble(), condition.path("value2").asDouble());
            case "FREQ" -> compareNumber(op, condition, request.recentCount(),
                    condition.path("value").asDouble(), condition.path("value2").asDouble());
            case "TIME" -> compareNumber(op, condition, hourOf(request, now),
                    condition.path("value").asDouble(), condition.path("value2").asDouble());
            case "REGION" -> compareString(op, condition, request.region());
            case "IP" -> compareString(op, condition, request.ipHash());
            case "DEVICE" -> compareString(op, condition, request.deviceHash());
            default -> ConditionResult.INVALID;
        };
    }

    private int hourOf(RiskRequest request, LocalDateTime now) {
        LocalDateTime occurrence = request.occurAt() == null ? now : request.occurAt();
        return occurrence.getHour();
    }

    private ConditionResult compareNumber(String op, JsonNode condition, double actual,
                                          double value, double value2) {
        if (!condition.has("value")) {
            return ConditionResult.INVALID;
        }
        return switch (op) {
            case "GT" -> actual > value ? ConditionResult.HIT : ConditionResult.MISS;
            case "GTE" -> actual >= value ? ConditionResult.HIT : ConditionResult.MISS;
            case "LT" -> actual < value ? ConditionResult.HIT : ConditionResult.MISS;
            case "LTE" -> actual <= value ? ConditionResult.HIT : ConditionResult.MISS;
            case "EQ" -> actual == value ? ConditionResult.HIT : ConditionResult.MISS;
            case "NE" -> actual != value ? ConditionResult.HIT : ConditionResult.MISS;
            case "BETWEEN" -> {
                if (!condition.has("value2")) {
                    yield ConditionResult.INVALID;
                }
                boolean inside = value <= value2
                        ? actual >= value && actual <= value2
                        : actual >= value || actual <= value2;
                yield inside ? ConditionResult.HIT : ConditionResult.MISS;
            }
            default -> ConditionResult.INVALID;
        };
    }

    private ConditionResult compareString(String op, JsonNode condition, String actual) {
        if (actual == null) {
            return ConditionResult.MISS;
        }
        JsonNode value = condition.path("value");
        if (value.isMissingNode() || value.isNull()) {
            return ConditionResult.INVALID;
        }
        return switch (op) {
            case "EQ" -> actual.equalsIgnoreCase(value.asText()) ? ConditionResult.HIT : ConditionResult.MISS;
            case "NE" -> actual.equalsIgnoreCase(value.asText()) ? ConditionResult.MISS : ConditionResult.HIT;
            case "IN" -> {
                if (!value.isArray()) {
                    yield ConditionResult.INVALID;
                }
                boolean any = false;
                for (JsonNode item : value) {
                    if (actual.equalsIgnoreCase(item.asText())) {
                        any = true;
                        break;
                    }
                }
                yield any ? ConditionResult.HIT : ConditionResult.MISS;
            }
            default -> ConditionResult.INVALID;
        };
    }

    private String describe(RuleView rule, RiskRequest request) {
        return switch (upper(rule.dimension())) {
            case "AMOUNT" -> "amount=" + request.amountFen();
            case "FREQ" -> "freq=" + request.recentCount();
            case "TIME" -> "hour=" + (request.occurAt() == null ? "" : request.occurAt().getHour());
            case "REGION" -> "region=" + safeText(request.region());
            case "IP" -> "ip=" + mask(request.ipHash());
            case "DEVICE" -> "device=" + mask(request.deviceHash());
            default -> "unknown";
        };
    }

    private static String mask(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 8 ? "****" : value.substring(0, 4) + "****" + value.substring(value.length() - 4);
    }

    private static String safeText(String value) {
        return value == null ? "" : value;
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private static <T> List<T> safe(List<T> list) {
        return list == null ? List.of() : list;
    }
}
