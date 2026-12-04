package com.pay.milipay.notify.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.notify.NotifyApi;
import com.pay.milipay.contracts.notify.NotifyApi.NotifyEvent;
import com.pay.milipay.contracts.notify.WebhookEndpointApi;
import com.pay.milipay.notify.entity.OutboxMessagePO;
import com.pay.milipay.notify.mapper.OutboxMessageMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 通知投递（P2-09）：事件落 Outbox → 读商户 Webhook 端点 → 签名 → HTTP 投递 →
 * 9 阶退避 → 死信可重投。通知失败不影响交易主链（调用方只写 Outbox，不同步等待投递）。
 *
 * <p>9 阶梯度取自 00 §8：立即/15s/30s/3m/10m/30m/1h/2h/6h，累计约 9h44m；
 * 每次尝试写一条 webhook_delivery（经契约，不直连商户表）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.notify", name = "enabled", havingValue = "true")
public class NotifyService implements NotifyApi {

    private static final Logger log = LoggerFactory.getLogger(NotifyService.class);
    /** 第 2–9 阶等待秒数；第 1 次立即发送。 */
    static final long[] BACKOFF_SECONDS = {15, 30, 180, 600, 1800, 3600, 7200, 21600};
    static final int MAX_ATTEMPTS = 9;
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final OutboxMessageMapper outboxMapper;
    private final WebhookEndpointApi endpointApi;
    private final AppCredentialApi credentialApi;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3)).build();

    @Value("${pay.notify.allow-http:false}")
    private boolean allowHttp;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.data.redis.core.StringRedisTemplate redisTemplate;

    @Value("${pay.notify.max-per-minute:600}")
    private int maxPerMinute;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private java.util.List<com.pay.milipay.notify.channel.MessageChannel> channels;

    public NotifyService(OutboxMessageMapper outboxMapper, WebhookEndpointApi endpointApi,
                         AppCredentialApi credentialApi, ObjectMapper objectMapper) {
        this.outboxMapper = outboxMapper;
        this.endpointApi = endpointApi;
        this.credentialApi = credentialApi;
        this.objectMapper = objectMapper;
    }

    /** 发布事件。同一 (aggregateType, aggregateId, eventType) 只落一条 Outbox。 */
    @Override
    public String publish(NotifyEvent event) {
        if (event == null || isBlank(event.aggregateType()) || isBlank(event.aggregateId())
                || isBlank(event.eventType()) || isBlank(event.payloadJson())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String messageNo = "MSG" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        OutboxMessagePO po = new OutboxMessagePO();
        po.messageNo = messageNo;
        po.tenantId = event.tenantId();
        po.aggregateType = event.aggregateType();
        po.aggregateId = event.aggregateId();
        po.eventType = event.eventType();
        po.payloadJson = event.payloadJson();
        po.status = "PENDING";
        po.retryCount = 0;
        po.nextRetryAt = LocalDateTime.now();
        try {
            outboxMapper.insert(po);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // event_id/聚合同源去重：同事件重复发布不再投递
            return "DUPLICATE";
        }
        return messageNo;
    }

    /** 扫描到期消息并投递；返回本轮处理条数。 */
    public int dispatchDue(int limit) {
        List<OutboxMessagePO> due = outboxMapper.selectList(new QueryWrapper<OutboxMessagePO>()
                .in("status", "PENDING", "FAILED")
                .le("next_retry_at", LocalDateTime.now())
                .orderByAsc("id").last("LIMIT " + Math.max(1, limit)));
        due.forEach(this::dispatchOne);
        return due.size();
    }

    /** 租户+事件类型分钟级频控；Redis 不可用时不阻断投递（可用性优先）。 */
    private boolean rateLimited(OutboxMessagePO message) {
        if (redisTemplate == null) {
            return false;
        }
        try {
            String key = "pay:notify:rate:" + message.tenantId + ":" + message.eventType
                    + ":" + (System.currentTimeMillis() / 60000);
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, java.time.Duration.ofMinutes(2));
            }
            return count != null && count > maxPerMinute;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 退订：停用端点；已入 Outbox 的消息仍按原记录投递，后续事件不再匹配。 */
    public void unsubscribe(String tenantId, String endpointNo) {
        endpointApi.setStatus(tenantId, endpointNo, "DISABLED");
    }

    public void subscribe(String tenantId, String endpointNo) {
        endpointApi.setStatus(tenantId, endpointNo, "ACTIVE");
    }

    /** 站内信：以 Outbox 作为消息记录，发布即完成（不走 HTTP 投递）。 */
    public String sendInbox(String tenantId, String title, String content) {
        String payload = writePayload(title, content);
        String messageNo = "MSG" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        OutboxMessagePO po = new OutboxMessagePO();
        po.messageNo = messageNo;
        po.tenantId = tenantId;
        po.aggregateType = "INBOX";
        po.aggregateId = messageNo;
        po.eventType = "inbox.message";
        po.payloadJson = payload;
        po.status = "PUBLISHED";
        po.retryCount = 0;
        po.publishedAt = LocalDateTime.now();
        outboxMapper.insert(po);
        return messageNo;
    }

    /** 邮件/短信：先渲染模板；通道未配置时落 DEAD，不伪造发送成功。 */
    public String sendEmail(String tenantId, String to, String subject, String template,
                            java.util.Map<String, String> params) {
        return sendChannel("EMAIL", tenantId, to, subject, template, params);
    }

    public String sendSms(String tenantId, String mobile, String template,
                          java.util.Map<String, String> params) {
        return sendChannel("SMS", tenantId, mobile, "SMS", template, params);
    }

    private String sendChannel(String code, String tenantId, String target, String subject,
                               String template, java.util.Map<String, String> params) {
        String content = com.pay.milipay.notify.channel.TemplateRenderer.render(template, params);
        String messageNo = "MSG" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        OutboxMessagePO po = new OutboxMessagePO();
        po.messageNo = messageNo;
        po.tenantId = tenantId;
        po.aggregateType = code;
        po.aggregateId = messageNo;
        po.eventType = code.toLowerCase() + ".message";
        po.payloadJson = writePayload(subject, content);
        po.retryCount = 0;
        boolean configured = channels != null && channels.stream()
                .anyMatch(c -> code.equals(c.channelCode()) && c.configured());
        po.status = configured ? "PENDING" : "DEAD";
        po.lastError = configured ? null : "CHANNEL_NOT_CONFIGURED";
        po.nextRetryAt = configured ? LocalDateTime.now() : null;
        outboxMapper.insert(po);
        return messageNo;
    }

    public List<OutboxMessagePO> inbox(String tenantId, int limit) {
        return outboxMapper.selectList(new QueryWrapper<OutboxMessagePO>()
                .eq("tenant_id", tenantId).eq("aggregate_type", "INBOX")
                .orderByDesc("id").last("LIMIT " + Math.max(1, limit)));
    }

    private String writePayload(String title, String content) {
        try {
            return objectMapper.writeValueAsString(Map.of("title", title == null ? "" : title,
                    "content", content == null ? "" : content));
        } catch (Exception e) {
            throw new IllegalStateException("payload encode failed", e);
        }
    }

    public String resend(String messageNo) {
        OutboxMessagePO po = outboxMapper.selectOne(new QueryWrapper<OutboxMessagePO>()
                .eq("message_no", messageNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        outboxMapper.update(null, new UpdateWrapper<OutboxMessagePO>()
                .eq("id", po.id)
                .set("status", "PENDING")
                .set("retry_count", 0)
                .set("next_retry_at", LocalDateTime.now())
                .set("last_error", null));
        return messageNo;
    }

    public List<OutboxMessagePO> list(String status) {
        QueryWrapper<OutboxMessagePO> query = new QueryWrapper<OutboxMessagePO>().orderByDesc("id");
        if (!isBlank(status)) {
            query.eq("status", status);
        }
        return outboxMapper.selectList(query);
    }

    private void dispatchOne(OutboxMessagePO message) {
        if (rateLimited(message)) {
            outboxMapper.update(null, new UpdateWrapper<OutboxMessagePO>()
                    .eq("id", message.id)
                    .set("status", "FAILED")
                    .set("next_retry_at", LocalDateTime.now().plusSeconds(60))
                    .set("last_error", "RATE_LIMITED"));
            return;
        }
        List<WebhookEndpointApi.Endpoint> endpoints =
                endpointApi.activeForTenant(message.tenantId, message.eventType);
        if (endpoints.isEmpty()) {
            dead(message, "NO_ENDPOINT");
            return;
        }
        boolean allOk = true;
        for (WebhookEndpointApi.Endpoint endpoint : endpoints) {
            Attempt attempt = send(message, endpoint);
            record(message, endpoint, attempt);
            allOk &= attempt.success();
        }
        if (allOk) {
            outboxMapper.update(null, new UpdateWrapper<OutboxMessagePO>()
                    .eq("id", message.id)
                    .set("status", "PUBLISHED")
                    .set("published_at", LocalDateTime.now()));
            return;
        }
        int retry = message.retryCount == null ? 0 : message.retryCount;
        retry++;
        if (retry >= MAX_ATTEMPTS) {
            dead(message, "MAX_ATTEMPTS");
        } else {
            outboxMapper.update(null, new UpdateWrapper<OutboxMessagePO>()
                    .eq("id", message.id)
                    .set("status", "FAILED")
                    .set("retry_count", retry)
                    .set("next_retry_at", LocalDateTime.now().plusSeconds(BACKOFF_SECONDS[retry - 1]))
                    .set("last_error", "delivery failed"));
        }
    }

    private Attempt send(OutboxMessagePO message, WebhookEndpointApi.Endpoint endpoint) {
        long start = System.nanoTime();
        if (endpoint.url() != null && endpoint.url().startsWith("http://") && !allowHttp) {
            return new Attempt(false, null, 0, "HTTP_NOT_ALLOWED");
        }
        try {
            var signOpt = credentialApi.sign(endpoint.appId(), canonical(message));
            String signature = signOpt.map(com.pay.milipay.contracts.merchant.AppCredentialApi.Signature::value).orElse("");
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("event_type", message.eventType);
            body.put("event_id", message.messageNo);
            body.put("occurred_at", java.time.OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).format(ISO));
            body.put("data", objectMapper.readTree(message.payloadJson));
            body.put("signature", signature);
            String json = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint.url()))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)).build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int cost = (int) ((System.nanoTime() - start) / 1_000_000L);
            boolean ok = response.statusCode() == 200
                    && response.body() != null && response.body().replace(" ", "").contains("\"code\":\"0\"");
            return new Attempt(ok, response.statusCode(), cost,
                    ok ? null : truncate("HTTP " + response.statusCode(), 256));
        } catch (Exception e) {
            int cost = (int) ((System.nanoTime() - start) / 1_000_000L);
            return new Attempt(false, null, cost, truncate(e.getClass().getSimpleName(), 256));
        }
    }

    private void record(OutboxMessagePO message, WebhookEndpointApi.Endpoint endpoint, Attempt attempt) {
        try {
            endpointApi.recordDelivery(new WebhookEndpointApi.Delivery(
                    "DL" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4),
                    endpoint.endpointNo(), message.tenantId, message.eventType, message.aggregateId,
                    (message.retryCount == null ? 0 : message.retryCount) + 1,
                    attempt.success() ? "SUCCESS" : "FAILED",
                    attempt.success() ? null : LocalDateTime.now().plusSeconds(
                            message.retryCount == null ? 15 : BACKOFF_SECONDS[
                                    Math.min(message.retryCount, BACKOFF_SECONDS.length - 1)]),
                    attempt.httpStatus(), attempt.costMs(), attempt.failReason()));
        } catch (RuntimeException e) {
            log.warn("delivery record failed endpoint={} event={}", endpoint.endpointNo(),
                    message.eventType);
        }
    }

    private void dead(OutboxMessagePO message, String reason) {
        outboxMapper.update(null, new UpdateWrapper<OutboxMessagePO>()
                .eq("id", message.id)
                .set("status", "DEAD")
                .set("last_error", reason));
    }

    /** 回调签名待签串：messageNo + eventType + sha256(payload)；签名密钥由 AppCredentialApi 内部解密。 */
    private String canonical(OutboxMessagePO message) {
        return message.messageNo + message.eventType + sha256(message.payloadJson);
    }

    private record Attempt(boolean success, Integer httpStatus, int costMs, String failReason) {
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
