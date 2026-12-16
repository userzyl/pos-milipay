package com.pay.milipay.crypto;

import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Collection;

/**
 * 支付宝证书 SN 计算（F16 / A06、A09）。
 *
 * <p>与官方 Java SDK 保持一致：</p>
 * <ul>
 *   <li>{@code app_cert_sn / alipay_cert_sn} = MD5(issuer.getName() + serialNumber.toString())，
 *       十六进制小写、左补 0 至 32 位（对应 {@code AlipaySignature.getCertSN}）；</li>
 *   <li>{@code alipay_root_cert_sn} = 证书链中签名算法 OID 以 {@code 1.2.840.113549.1.1}
 *       开头的证书逐个算 SN，再用 {@code _} 连接（对应 {@code AntCertificationUtil.getRootCertSN}）。</li>
 * </ul>
 *
 * <p>序列号必须用 {@link BigInteger#toString()} 的十进制，不能自行按十六进制拼接——
 * 这是与网关校验不一致最常见的原因（N8）。</p>
 */
public final class CertSnCalculator {

    private static final String RSA_SIGN_OID_PREFIX = "1.2.840.113549.1.1";

    private CertSnCalculator() {
    }

    /** 单张证书 SN（PEM 或 DER 均可）。 */
    public static String certSn(String pemOrDer) {
        return certSn(firstCertificate(pemOrDer));
    }

    /** 单张证书 SN。 */
    public static String certSn(X509Certificate certificate) {
        if (certificate == null) {
            throw new CryptoException("证书为空，无法计算 SN");
        }
        return md5Hex(certificate.getIssuerX500Principal().getName()
                + certificate.getSerialNumber());
    }

    /** 根证书链 SN：只取 RSA 签名算法证书，逐个算 SN 后用 {@code _} 连接；无匹配返回 null。 */
    public static String rootCertSn(String pemChain) {
        Collection<? extends java.security.cert.Certificate> certificates =
                readCertificates(pemChain);
        StringBuilder result = new StringBuilder();
        for (java.security.cert.Certificate certificate : certificates) {
            if (!(certificate instanceof X509Certificate x509)) {
                continue;
            }
            String sigAlgOid = x509.getSigAlgOID();
            if (sigAlgOid == null || !sigAlgOid.startsWith(RSA_SIGN_OID_PREFIX)) {
                continue;
            }
            if (result.length() > 0) {
                result.append('_');
            }
            result.append(certSn(x509));
        }
        return result.length() == 0 ? null : result.toString();
    }

    private static X509Certificate firstCertificate(String pemOrDer) {
        Collection<? extends java.security.cert.Certificate> certificates =
                readCertificates(pemOrDer);
        for (java.security.cert.Certificate certificate : certificates) {
            if (certificate instanceof X509Certificate x509) {
                return x509;
            }
        }
        throw new CryptoException("未解析到 X.509 证书");
    }

    private static Collection<? extends java.security.cert.Certificate> readCertificates(
            String pemOrDer) {
        if (pemOrDer == null || pemOrDer.isBlank()) {
            throw new CryptoException("证书内容为空");
        }
        try {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            return factory.generateCertificates(
                    new ByteArrayInputStream(pemOrDer.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new CryptoException("证书解析失败: " + e.getMessage(), e);
        }
    }

    private static String md5Hex(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5")
                    .digest(content.getBytes(StandardCharsets.UTF_8));
            String hex = new BigInteger(1, digest).toString(16);
            // BigInteger 会省略前导 0，SDK 用 fillMD5 补齐到 32 位
            return "0".repeat(32 - hex.length()) + hex;
        } catch (Exception e) {
            throw new CryptoException("证书 SN 计算失败: " + e.getMessage(), e);
        }
    }
}
