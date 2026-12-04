package com.pay.milipay.recon.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.recon.entity.ReconFilePO;
import com.pay.milipay.recon.mapper.ReconFileMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 渠道账单文件登记与解析（P2-11 核心）：CSV 行格式 pay_no,amount,fee,status。
 * 文件摘要重复记 DUPLICATE；解析失败保留 FAILED 记录（“没对账”与“没收到文件”可区分）。
 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconFileService {

    private final ReconFileMapper mapper;

    public ReconFileService(ReconFileMapper mapper) {
        this.mapper = mapper;
    }

    public record ParseResult(ReconFilePO file, List<ReconService.Line> lines) {
    }

    /**
     * 从短时签名 URL 拉取账单文件再解析。只做 HTTP GET，不持有对象存储密钥；
     * 非 200 视为下载失败，不落 PARSED。
     */
    public ParseResult pullAndParse(String channelCode, LocalDate settleDate, String url,
                                    String fileName) {
        try {
            java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(5)).build();
            java.net.http.HttpRequest request = java.net.http.HttpRequest
                    .newBuilder(java.net.URI.create(url))
                    .timeout(java.time.Duration.ofSeconds(10)).GET().build();
            java.net.http.HttpResponse<String> response = client.send(request,
                    java.net.http.HttpResponse.BodyHandlers.ofString(java.nio.charset.StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IllegalStateException("bill download failed: " + response.statusCode());
            }
            return registerAndParse(channelCode, settleDate, fileName, response.body());
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("bill download failed", e);
        }
    }

    public ParseResult registerAndParse(String channelCode, LocalDate settleDate, String fileName,
                                        String content) {
        String hash = sha256(content == null ? "" : content);
        ReconFilePO existing = mapper.selectOne(new QueryWrapper<ReconFilePO>()
                .eq("channel_code", channelCode).eq("settle_date", settleDate)
                .eq("file_hash", hash).last("LIMIT 1"));
        if (existing != null) {
            return new ParseResult(existing, List.of());
        }
        ReconFilePO file = new ReconFilePO();
        file.fileNo = "RF" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        file.channelCode = channelCode;
        file.settleDate = settleDate;
        file.fileName = fileName;
        file.fileHash = hash;
        file.fetchAt = LocalDateTime.now();
        List<ReconService.Line> lines = new ArrayList<>();
        long amount = 0;
        try {
            String[] rows = content == null ? new String[0] : content.split("\r?\n");
            for (String row : rows) {
                if (row == null || row.isBlank() || row.startsWith("#")) {
                    continue;
                }
                String[] cols = row.split(",");
                if (cols.length < 4) {
                    throw new IllegalArgumentException("bad row");
                }
                long amt = Long.parseLong(cols[1].trim());
                long fee = Long.parseLong(cols[2].trim());
                lines.add(new ReconService.Line(null, null, cols[0].trim(), cols[0].trim(),
                        amt, fee, cols[3].trim()));
                amount += amt;
            }
            file.status = "PARSED";
            file.fileRows = lines.size();
            file.fileAmount = amount;
        } catch (RuntimeException e) {
            file.status = "FAILED";
            file.errorMsg = "parse error";
        }
        mapper.insert(file);
        return new ParseResult(file, file.status.equals("PARSED") ? lines : List.of());
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
