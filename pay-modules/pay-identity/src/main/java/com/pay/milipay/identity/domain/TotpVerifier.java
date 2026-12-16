package com.pay.milipay.identity.domain;

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * F12：RFC 6238 TOTP（HMAC-SHA1、30 秒步长、±1 窗口、同一口令只接受一次）。
 *
 * <p>只用 JDK {@code javax.crypto}，不引入第三方 TOTP 库（§2.8 不新增无必要依赖）。
 * 密钥按 Base32（RFC 4648）解析；无法解析时一律判失败，不回落明文比较。</p>
 *
 * <p><b>重放保护</b>：进程内按用户记录"最近一次接受的步长"，同一口令（同一步长）只接受一次。
 * 多实例部署时需改为共享存储（Redis/DB），当前实现按单实例假设，已登记为已知限制。</p>
 */
public final class TotpVerifier {

    private static final int STEP_SECONDS = 30;
    private static final int DIGITS = 6;
    private static final int MAX_REPLAY_ENTRIES = 10_000;
    private static final ConcurrentMap<String, Long> LAST_ACCEPTED_STEP = new ConcurrentHashMap<>();
    private static final char[] BASE32 =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();

    private TotpVerifier() {
    }

    /**
     * 校验并消费一次动态码。
     *
     * @param userNo      账号（重放保护键）
     * @param secret      Base32 密钥
     * @param code        用户输入的 6 位码
     * @param epochSecond 当前秒级时间戳（UTC）
     * @return 通过返回 true；格式错、窗口不符、密钥不可解析、重放均返回 false
     */
    public static boolean verifyOnce(String userNo, String secret, String code, long epochSecond) {
        if (userNo == null || userNo.isBlank() || !validCode(code)) {
            return false;
        }
        long matched = matchedStep(secret, code, epochSecond);
        if (matched < 0) {
            return false;
        }
        final long step = matched;
        if (LAST_ACCEPTED_STEP.size() > MAX_REPLAY_ENTRIES) {
            LAST_ACCEPTED_STEP.clear();
        }
        final boolean[] accepted = {false};
        LAST_ACCEPTED_STEP.compute(userNo, (key, previous) -> {
            if (previous != null && step <= previous) {
                accepted[0] = false;
                return previous;
            }
            accepted[0] = true;
            return step;
        });
        return accepted[0];
    }

    /** 仅校验、不消费（供试算/诊断）；生产登录必须用 {@link #verifyOnce}。 */
    public static boolean verify(String secret, String code, long epochSecond) {
        return validCode(code) && matchedStep(secret, code, epochSecond) >= 0;
    }

    /** 生成指定时刻的 6 位动态码（供测试与运维核对，不参与登录）。 */
    public static String codeAt(String secret, long epochSecond) {
        return generate(secret, epochSecond / STEP_SECONDS);
    }

    private static long matchedStep(String secret, String code, long epochSecond) {
        if (secret == null || secret.isBlank()) {
            return -1L;
        }
        long current = epochSecond / STEP_SECONDS;
        for (long candidate : new long[]{current - 1, current, current + 1}) {
            if (code.equals(generate(secret, candidate))) {
                return candidate;
            }
        }
        return -1L;
    }

    private static String generate(String secret, long counter) {
        byte[] key = decodeBase32(secret);
        if (key == null || key.length == 0) {
            return "";
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(counterBytes(counter));
            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24)
                    | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8)
                    | (hash[offset + 3] & 0xff);
            int otp = binary % 1_000_000;
            return String.format("%0" + DIGITS + "d", otp);
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] counterBytes(long counter) {
        byte[] bytes = new byte[8];
        for (int i = 7; i >= 0; i--) {
            bytes[i] = (byte) (counter & 0xff);
            counter >>>= 8;
        }
        return bytes;
    }

    private static boolean validCode(String code) {
        return code != null && code.length() == DIGITS && code.chars().allMatch(Character::isDigit);
    }

    /** RFC 4648 Base32 解码；忽略空格/连字符/等号，大小写不敏感。非法返回 null。 */
    static byte[] decodeBase32(String value) {
        String normalized = value.replaceAll("[\\s\\-=]", "").toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }
        int buffer = 0;
        int bitsLeft = 0;
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < normalized.length(); i++) {
            int index = indexOf(normalized.charAt(i));
            if (index < 0) {
                return null;
            }
            buffer = (buffer << 5) | index;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                out.write((buffer >> (bitsLeft - 8)) & 0xff);
                bitsLeft -= 8;
            }
        }
        return out.toByteArray();
    }

    private static int indexOf(char c) {
        for (int i = 0; i < BASE32.length; i++) {
            if (BASE32[i] == c) {
                return i;
            }
        }
        return -1;
    }
}
