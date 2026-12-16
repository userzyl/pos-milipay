package com.pay.milipay.adapters.wxpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * P-D3 / W18：微信服务商进件接口族（applyment4sub）。
 *
 * <p>只实现提交、按申请单号查询、按业务编号查询；电商收付通（/v3/ecommerce/）
 * 按裁决 3 不实现。敏感字段用微信支付公钥 RSA-OAEP(SHA-1) 加密，请求头
 * {@code Wechatpay-Serial} 取公钥 ID（缺失时退化为商户证书序列号并告警）。</p>
 */
public class WxApplymentApi {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String SUBMIT_FALLBACK = "/v3/applyment4sub/applyment/";
    private static final String QUERY_ID_FALLBACK =
            "/v3/applyment4sub/applyment/applyment_id/{applyment_id}";
    private static final String QUERY_CODE_FALLBACK =
            "/v3/applyment4sub/applyment/business_code/{business_code}";

    private final WxPayAdapter owner;

    public WxApplymentApi(WxPayAdapter owner) {
        this.owner = owner;
    }

    public ChannelAdapter.ApplymentResult submit(ChannelAdapter.ApplymentCommand command) {
        if (command == null || command.businessCode() == null || command.businessCode().isBlank()) {
            throw new IllegalArgumentException("business_code required");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("business_code", command.businessCode());
        if (command.fields() != null) {
            body.putAll(command.fields());
        }
        if (command.sensitiveFields() != null) {
            applySensitiveFields(body, command.sensitiveFields(), this::encrypt);
        }
        String path = owner.apiPath("APPLYMENT_SUBMIT", SUBMIT_FALLBACK);
        return call("POST", path, toJson(body));
    }

    /**
     * P-D3 / W18：媒体上传 {@code POST /v3/merchant/media/upload}。
     * meta 含 filename/sha256，file 为原始字节；返回 media_id，供进件资料引用。
     */
    public String uploadMedia(byte[] file, String filename) {
        if (file == null || file.length == 0 || filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("WXPAY: media file and filename required");
        }
        try {
            String sha256 = sha256Hex(file);
            String meta = "{\"filename\":\"" + filename + "\",\"sha256\":\"" + sha256 + "\"}";
            String boundary = "----MiliPay" + java.util.UUID.randomUUID().toString().replace("-", "");
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            out.write(("--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"meta\"; filename=\"meta.json\"\r\n"
                    + "Content-Type: application/json\r\n\r\n"
                    + meta + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename
                    + "\"\r\nContent-Type: application/octet-stream\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            out.write(file);
            out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            byte[] body = out.toByteArray();
            String path = owner.apiPath("MEDIA_UPLOAD", "/v3/merchant/media/upload");
            HttpRequest request = owner.requestRaw("POST", path, body,
                    "multipart/form-data; boundary=" + boundary);
            HttpResponse<String> response = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(3)).build()
                    .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200 && response.statusCode() != 201) {
                throw new AdapterNotReadyException("WXPAY: media upload http " + response.statusCode());
            }
            if (!owner.verifySignedResponse(response)) {
                throw new AdapterNotReadyException("WXPAY: media upload response signature invalid");
            }
            return JSON.readTree(response.body()).path("media_id").asText(null);
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            throw new AdapterNotReadyException("WXPAY: media upload failed");
        }
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder builder = new StringBuilder(64);
        for (byte value : digest) {
            builder.append(String.format("%02x", value));
        }
        return builder.toString();
    }

    public ChannelAdapter.ApplymentResult query(ChannelAdapter.ApplymentQueryCommand command) {        if (command == null) {
            throw new IllegalArgumentException("query command required");
        }
        boolean byId = command.applymentId() != null && !command.applymentId().isBlank();
        String path = byId
                ? owner.apiPath("APPLYMENT_QUERY_ID", QUERY_ID_FALLBACK)
                        .replace("{applyment_id}", command.applymentId())
                : owner.apiPath("APPLYMENT_QUERY_CODE", QUERY_CODE_FALLBACK)
                        .replace("{business_code}", command.businessCode() == null
                                ? "" : command.businessCode());
        return call("GET", path, "");
    }

    private ChannelAdapter.ApplymentResult call(String method, String path, String body) {
        try {
            HttpRequest base = owner.request(method, path, body);
            String serial = owner.wxPublicKeyId();
            HttpRequest request = base;
            if (serial != null && !serial.isBlank()) {
                request = HttpRequest.newBuilder(base, (name, value) -> true)
                        .setHeader("Wechatpay-Serial", serial)
                        .build();
            }
            HttpResponse<String> response = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(3)).build()
                    .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200 && response.statusCode() != 201) {
                throw new AdapterNotReadyException("WXPAY: applyment http " + response.statusCode());
            }
            if (!owner.verifySignedResponse(response)) {
                throw new AdapterNotReadyException("WXPAY: applyment response signature invalid");
            }
            return parse(response.body());
        } catch (AdapterNotReadyException e) {
            throw e;
        } catch (Exception e) {
            throw new AdapterNotReadyException("WXPAY: applyment request failed");
        }
    }

    private ChannelAdapter.ApplymentResult parse(String body) throws Exception {
        JsonNode node = JSON.readTree(body);
        String state = node.path("applyment_state").asText("");
        String subMchid = node.path("sub_mchid").asText(null);
        JsonNode audit = node.path("audit_detail");
        String auditJson = audit.isMissingNode() || audit.isNull() ? null : audit.toString();
        return new ChannelAdapter.ApplymentResult(
                node.path("business_code").asText(null),
                node.path("applyment_id").asText(null),
                subMchid == null || subMchid.isBlank() ? null : subMchid,
                node.path("sign_url").asText(null),
                state,
                node.path("applyment_state_msg").asText(null),
                auditJson,
                WxApplymentStateMapper.finished(state, subMchid));
    }

    /**
     * 敏感字段写入：键支持 "{组.字段}" 点路径（P1-9 / W18：bank_account_info.account_name、
     * bank_account_info.account_number 等嵌套敏感字段），加密后写回嵌套资料组；
     * 无点路径的键保持原有顶层行为。包级可见以便单测加密写回逻辑（不触网）。
     */
    static void applySensitiveFields(Map<String, Object> body, Map<String, String> sensitive,
                                     java.util.function.UnaryOperator<String> encryptor) {
        sensitive.forEach((key, value) -> {
            if (value == null || value.isBlank()) {
                return;
            }
            String encrypted = encryptor.apply(value);
            String[] path = key.split("\\.");
            Map<String, Object> cursor = body;
            for (int i = 0; i < path.length - 1; i++) {
                Object next = cursor.get(path[i]);
                if (next instanceof Map<?, ?> existing) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> cast = (Map<String, Object>) existing;
                    cursor = cast;
                } else {
                    Map<String, Object> created = new LinkedHashMap<>();
                    cursor.put(path[i], created);
                    cursor = created;
                }
            }
            cursor.put(path[path.length - 1], encrypted);
        });
    }

    /** 敏感字段加密：RSA/ECB/OAEPWithSHA-1AndMGF1Padding → Base64（N3 未核实，联调确认）。 */
    private String encrypt(String plaintext) {
        String pem = owner.encryptionPublicKeyPem();
        if (pem == null || pem.isBlank()) {
            throw new AdapterNotReadyException("WXPAY: wechat pay public key required for applyment");
        }
        try {
            String normalized = pem.replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "").replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(normalized);
            PublicKey publicKey = java.security.KeyFactory.getInstance("RSA")
                    .generatePublic(new java.security.spec.X509EncodedKeySpec(der));
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance(
                    "RSA/ECB/OAEPWithSHA-1AndMGF1Padding");
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, publicKey);
            return Base64.getEncoder().encodeToString(
                    cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new AdapterNotReadyException("WXPAY: applyment sensitive field encryption failed");
        }
    }

    private static String toJson(Map<String, Object> body) {
        try {
            return JSON.writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalArgumentException("cannot serialize applyment body", e);
        }
    }
}
