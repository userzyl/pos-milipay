package com.pay.milipay.adapters.wxpay.v2;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.wxpay.WxPayAdapter;
import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * 微信支付 APIv2 出入口（S13 / V204）。
 *
 * <p>只承担 V2 的协议转换：XML 报文组装/解析、APIv2 密钥签名与应答验签、
 * 双向 TLS（撤销接口）。业务状态映射由 {@link WxV2MicropayApi} 与
 * {@link WxV2ReverseApi} 负责，APIv3 路径不受影响。</p>
 *
 * <p>安全约束：XML 解析禁用 DTD 与外部实体（XXE）；签名参数剔除空值与
 * {@code sign} 本身；应答验签支持渠道新增的扩展字段（V204）。</p>
 */
public final class WxV2Client {

    /** V2 凭证与签名配置。 */
    public record Config(String baseUrl, String apiV2Key, String signType,
                         String privateKeyPem, String clientCertPem) {

        public boolean hasApiKey() {
            return apiV2Key != null && apiV2Key.getBytes(StandardCharsets.UTF_8).length == 32;
        }

        public boolean hasClientCert() {
            return privateKeyPem != null && !privateKeyPem.isBlank()
                    && clientCertPem != null && !clientCertPem.isBlank();
        }

        /** N10：服务商文档未列 sign_type，默认 MD5；HMAC-SHA256 作为可配置项。 */
        public boolean hmac() {
            return "HMAC-SHA256".equalsIgnoreCase(signType == null ? "" : signType.trim());
        }
    }

    private final Config config;
    private final HttpClient client;
    private volatile HttpClient mutualTlsClient;

    public WxV2Client(Config config) {
        this.config = config;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).build();
    }

    /**
     * 发送并解析 V2 请求。
     *
     * @param path      相对路径（如 {@code /pay/micropay}）
     * @param params    业务参数（会被补齐 nonce_str、sign_type、sign）
     * @param mutualTls 是否双向 TLS（撤销接口必须是 true）
     * @return 应答键值；HTTP 非 200 或报文不可解析时返回空 Map（调用方按未知处理）
     */
    public Map<String, String> post(String path, Map<String, String> params, boolean mutualTls) {
        if (!config.hasApiKey()) {
            throw new AdapterNotReadyException("WXPAY: APIv2 key required");
        }
        Map<String, String> signed = signedParams(params);
        String body = toXml(signed);
        Exception last = null;
        // V2 通用基线：仅网络超时/IO 错误重试一次；业务失败不重试。
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl() + path))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "text/xml; charset=UTF-8")
                        .header("Accept", "text/xml")
                        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> response = (mutualTls && baseUrl().startsWith("https://")
                        ? mutualTlsClient() : client)
                        .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() != 200) {
                    return Map.of();
                }
                return parseXml(response.body());
            } catch (AdapterNotReadyException e) {
                throw e;
            } catch (java.io.IOException e) {
                last = e;
            } catch (Exception e) {
                last = e;
                break;
            }
        }
        return Map.of();
    }

    /** 应答验签：剔除 sign 后按同一规则重算，支持渠道新增扩展字段（V204）。 */
    public boolean verify(Map<String, String> response) {
        if (response == null || response.isEmpty() || !config.hasApiKey()) {
            return false;
        }
        String sign = response.get("sign");
        if (sign == null || sign.isBlank()) {
            return false;
        }
        return sign.equalsIgnoreCase(sign(response, config.apiV2Key(),
                config.hmac() ? "HMAC-SHA256" : "MD5"));
    }

    /** 补齐 nonce_str、sign_type（仅 HMAC）与 sign。 */
    public Map<String, String> signedParams(Map<String, String> params) {
        Map<String, String> values = new LinkedHashMap<>();
        if (params != null) {
            params.forEach((key, value) -> {
                if (key != null && value != null && !value.isBlank() && !"sign".equals(key)) {
                    values.put(key, value);
                }
            });
        }
        values.putIfAbsent("nonce_str", randomNonce());
        if (config.hmac()) {
            values.put("sign_type", "HMAC-SHA256");
        }
        values.put("sign", sign(values, config.apiV2Key(),
                config.hmac() ? "HMAC-SHA256" : "MD5"));
        return values;
    }

    /** V204 签名：非空参数按参数名 ASCII 升序拼 k=v&…，末尾拼 &key=APIv2密钥。 */
    public static String sign(Map<String, String> params, String apiKey, String signType) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, String> entry : new TreeMap<>(params).entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || "sign".equals(key) || value == null || value.isBlank()) {
                continue;
            }
            builder.append(key).append('=').append(value).append('&');
        }
        String stringSignTemp = builder.append("key=").append(apiKey == null ? "" : apiKey)
                .toString();
        return digest(stringSignTemp, apiKey, signType);
    }

    private static String digest(String stringSignTemp, String apiKey, String signType) {
        try {
            if ("HMAC-SHA256".equalsIgnoreCase(signType)) {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec((apiKey == null ? "" : apiKey)
                        .getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
                return toHex(mac.doFinal(stringSignTemp.getBytes(StandardCharsets.UTF_8)));
            }
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            return toHex(md5.digest(stringSignTemp.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("WXPAY: sign failed", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(Character.forDigit((value >> 4) & 0xF, 16))
                    .append(Character.forDigit(value & 0xF, 16));
        }
        return builder.toString().toUpperCase(java.util.Locale.ROOT);
    }

    /** 组装 XML；文本节点做实体转义，拒绝空键。 */
    public static String toXml(Map<String, String> params) {
        StringBuilder xml = new StringBuilder("<xml>");
        params.forEach((key, value) -> {
            if (key == null || key.isBlank() || value == null) {
                return;
            }
            xml.append('<').append(key).append('>')
                    .append(escape(value))
                    .append("</").append(key).append('>');
        });
        return xml.append("</xml>").toString();
    }

    /** 解析 XML；禁用 DTD/外部实体，防 XXE。 */
    public static Map<String, String> parseXml(String xml) {
        if (xml == null || xml.isBlank()) {
            return Map.of();
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
            // 拒绝 DOCTYPE 时不向 stderr 打印致命错误（属预期防护，不是故障）
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler() {
                @Override
                public void fatalError(org.xml.sax.SAXParseException e)
                        throws org.xml.sax.SAXException {
                    throw e;
                }
            });
            Document document = builder.parse(new InputSource(new StringReader(xml)));
            Map<String, String> values = new LinkedHashMap<>();
            NodeList children = document.getDocumentElement().getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (node instanceof Element element) {
                    values.put(element.getTagName(), element.getTextContent() == null
                            ? "" : element.getTextContent().trim());
                }
            }
            return values;
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static String randomNonce() {
        return java.util.UUID.randomUUID().toString().replace("-", "");
    }

    private String baseUrl() {
        String base = config.baseUrl() == null ? "" : config.baseUrl().trim();
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    /** 双向 TLS：用商户 API 证书 PEM + 私钥在内存构造 KeyStore，不落盘（V204/V209）。 */
    private HttpClient mutualTlsClient() {
        HttpClient existing = mutualTlsClient;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (mutualTlsClient != null) {
                return mutualTlsClient;
            }
            if (!config.hasClientCert()) {
                throw new AdapterNotReadyException("WXPAY: client cert required for reverse");
            }
            try {
                PrivateKey privateKey = WxPayAdapter.loadPrivateKey(config.privateKeyPem());
                CertificateFactory certificateFactory = CertificateFactory.getInstance("X.509");
                X509Certificate certificate = (X509Certificate) certificateFactory.generateCertificate(
                        new ByteArrayInputStream(config.clientCertPem().getBytes(StandardCharsets.UTF_8)));
                char[] password = "milipay".toCharArray();
                KeyStore keyStore = KeyStore.getInstance("PKCS12");
                keyStore.load(null, null);
                keyStore.setKeyEntry("client", privateKey, password,
                        new Certificate[] {certificate});
                KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(
                        KeyManagerFactory.getDefaultAlgorithm());
                keyManagerFactory.init(keyStore, password);
                SSLContext sslContext = SSLContext.getInstance("TLS");
                sslContext.init(keyManagerFactory.getKeyManagers(), null, null);
                mutualTlsClient = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(3))
                        .sslContext(sslContext).build();
                return mutualTlsClient;
            } catch (AdapterNotReadyException e) {
                throw e;
            } catch (Exception e) {
                throw new AdapterNotReadyException("WXPAY: invalid client cert or private key");
            }
        }
    }
}
