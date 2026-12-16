package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.export.CsvExport;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.govern.repository.model.ExportAuditPO;
import com.pay.milipay.govern.repository.model.ExportTaskPO;
import com.pay.milipay.govern.repository.ExportAuditRepository;
import com.pay.milipay.govern.repository.ExportTaskRepository;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 导出任务（02/12 §8、26 T-111）。
 *
 * <p>提交只落 PENDING 并交给后台线程执行；文件写到配置目录（默认系统临时目录）。
 * 生产应替换为受控对象存储 + 短签名 URL；本实现不把绝对路径返回给客户端。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ExportTaskServiceImpl implements ExportTaskService {

    private final ExportTaskRepository mapper;
    private final ExportAuditRepository auditMapper;
    private final Path exportDir;
    private final ExecutorService executor = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "export-task");
        thread.setDaemon(true);
        return thread;
    });

    public ExportTaskServiceImpl(ExportTaskRepository mapper, ExportAuditRepository auditMapper,
                             @Value("${pay.export.dir:}") String configuredDir) {
        this.mapper = mapper;
        this.auditMapper = auditMapper;
        String dir = configuredDir == null || configuredDir.isBlank()
                ? Paths.get(System.getProperty("java.io.tmpdir"), "pos-milipay-exports").toString()
                : configuredDir;
        this.exportDir = Paths.get(dir).toAbsolutePath().normalize();
    }

    /** 提交任务：立即返回 PENDING；执行失败落 FAILED，不伪造 DONE。 */
    public ExportTaskPO submit(ExportSubmission submission) {
        // §3.12.3 幂等：同一筛选 + 同一操作人 5 分钟内重复提交返回同一任务
        String idempotencyKey = idempotencyKey(submission);
        ExportTaskPO existing = findByKey(submission.tenantId(), idempotencyKey);
        if (existing != null && !isExpiredIdempotencyWindow(existing)) {
            // 已完成或仍在跑：直接返回，不重复生成文件
            if (!"FAILED".equals(existing.status)) {
                return existing;
            }
            // 失败任务允许重试：清空幂等键后新建（保留原失败记录）
            clearIdempotencyKey(existing);
        }

        ExportTaskPO po = new ExportTaskPO();
        po.exportNo = "EX" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().substring(0, 6);
        po.tenantId = submission.tenantId();
        po.exportType = submission.exportType();
        po.filterJson = submission.filterJson();
        po.idempotencyKey = idempotencyKey;
        po.purpose = submission.purpose();
        po.status = "PENDING";
        po.createdBy = submission.operator() == null ? "SYSTEM" : submission.operator();
        po.downloadCount = 0;
        // B6c-P3-3：提交响应必须带治理字段；DB 默认值不回填 PO，由应用侧显式写入。
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        String traceId = TraceContext.traceId();
        po.traceId = traceId == null || traceId.isBlank() ? TraceContext.newId("tr") : traceId;
        mapper.insert(po);
        // SEC-01：异步导出线程必须携带提交时的租户主体，否则闸四会 fail-closed。
        com.pay.milipay.isolation.context.TenantPrincipal context =
                com.pay.milipay.isolation.context.TenantContext.current() == null
                        ? com.pay.milipay.isolation.context.TenantPrincipal.platform(po.createdBy)
                        : com.pay.milipay.isolation.context.TenantContext.current();
        executor.submit(() -> {
            try {
                com.pay.milipay.isolation.context.TenantContext.set(context);
                run(po.exportNo, submission.data());
            } finally {
                com.pay.milipay.isolation.context.TenantContext.clear();
            }
        });
        return po;
    }

    /** 同步提交：≤5000 行时直接执行完再返回，避免为小结果集排一次后台队列。 */
    public ExportTaskPO submitSync(ExportSubmission submission) {
        ExportTaskPO task = submit(submission);
        if (!"PENDING".equals(task.status)) {
            // 幂等命中：已是 DONE/RUNNING，直接返回
            return task;
        }
        run(task.exportNo, submission.data());
        return find(task.exportNo);
    }

    /** 幂等键：筛选条件 + 操作人 + 5 分钟时间片（同片内同键）。 */
    private String idempotencyKey(ExportSubmission submission) {
        long slot = System.currentTimeMillis() / (5 * 60 * 1000L);
        String raw = (submission.tenantId() == null ? "" : submission.tenantId())
                + "|" + (submission.exportType() == null ? "" : submission.exportType())
                + "|" + (submission.filterJson() == null ? "" : submission.filterJson())
                + "|" + (submission.operator() == null ? "SYSTEM" : submission.operator())
                + "|" + slot;
        return sha256(raw);
    }

    private ExportTaskPO findByKey(String tenantId, String key) {
        if (key == null) {
            return null;
        }
        try {
            return mapper.selectOne(new Query<ExportTaskPO>()
                    .eq("tenant_id", tenantId).eq("idempotency_key", key).last("LIMIT 1"));
        } catch (RuntimeException e) {
            // 表未升级（缺列）时不阻断导出，退回无幂等行为
            return null;
        }
    }

    private boolean isExpiredIdempotencyWindow(ExportTaskPO po) {
        return po.createdAt != null
                && po.createdAt.isBefore(LocalDateTime.now().minusMinutes(5));
    }

    private void clearIdempotencyKey(ExportTaskPO po) {
        po.idempotencyKey = null;
        try {
            mapper.updateById(po);
        } catch (RuntimeException ignored) {
            // 表未升级：忽略
        }
    }

    /** 同步执行，供后台线程与单测复用。 */
    public void run(String exportNo, Supplier<List<Map<String, Object>>> data) {
        ExportTaskPO po = find(exportNo);
        po.status = "RUNNING";
        mapper.updateById(po);
        try {
            List<Map<String, Object>> rows = data.get();
            String fileName = exportNo + ".csv";
            writeCsv(fileName, po, rows);
            po.rowCnt = rows.size();
            po.fileRef = fileName;
            // §3.12.3：文件哈希证明"下载的这份就是当时导出的那份"
            po.fileHash = sha256OfFile(exportDir.resolve(fileName));
            po.expireAt = LocalDateTime.now().plusDays(LINK_VALID_DAYS);
            po.status = "DONE";
            po.finishedAt = LocalDateTime.now();
            mapper.updateById(po);
            writeAudit(po, po.rowCnt, null);
        } catch (RuntimeException | IOException failure) {
            po.status = "FAILED";
            po.finishedAt = LocalDateTime.now();
            mapper.updateById(po);
            // T-112：失败导出同样留痕，row_cnt 为空并记录失败原因，便于追责与重跑。
            String reason = failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage();
            writeAudit(po, null, truncate(reason, 128));
        }
    }

    private void writeAudit(ExportTaskPO po, Integer rowCnt, String failReason) {
        ExportAuditPO audit = new ExportAuditPO();
        audit.auditNo = "EA" + UUID.randomUUID().toString().substring(0, 12);
        audit.exportNo = po.exportNo;
        audit.operator = po.createdBy;
        audit.scope = po.exportType + ":" + (po.tenantId == null ? "ALL" : po.tenantId);
        // §3.12.3 / §15.6.1：用途、筛选快照、文件哈希、下载次数必须入审计
        audit.purpose = po.purpose;
        audit.filterSnapshot = po.filterJson;
        audit.fileHash = po.fileHash;
        audit.downloadCount = po.downloadCount == null ? 0 : po.downloadCount;
        audit.rowCnt = rowCnt;
        audit.failReason = failReason;
        audit.tenantId = po.tenantId;
        audit.createdAt = LocalDateTime.now();
        auditMapper.insert(audit);
    }

    /** 文件 SHA-256；读不到返回 null（不阻断导出，审计留有缺口由报告标注）。 */
    private String sha256OfFile(Path file) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] bytes = java.nio.file.Files.readAllBytes(file);
            return java.util.HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception e) {
            return null;
        }
    }

    private static String sha256(String value) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of()
                    .formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String truncate(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max);
    }

    public ExportTaskPO find(String exportNo) {
        ExportTaskPO po = mapper.selectOne(new Query<ExportTaskPO>()
                .eq("export_no", exportNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    /** 下载文件；只有 DONE、未过期且文件确实存在的任务才返回。 */
    public Path requireFile(String exportNo) {
        ExportTaskPO po = find(exportNo);
        if (!"DONE".equals(po.status) || po.fileRef == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "导出任务尚未完成");
        }
        // §3.12.3：下载链接 7 天有效，过期需重新导出
        if (po.expireAt != null && po.expireAt.isBefore(LocalDateTime.now())) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "下载链接已过期，请重新导出");
        }
        Path file = exportDir.resolve(po.fileRef).normalize();
        if (!file.startsWith(exportDir) || !Files.exists(file)) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        // 下载次数计数：二次下载被记录（§15.6.4 验收要点 4）
        po.downloadCount = (po.downloadCount == null ? 0 : po.downloadCount) + 1;
        try {
            mapper.updateById(po);
        } catch (RuntimeException ignored) {
            // 表未升级：不阻断下载
        }
        return file;
    }

    public String fileName(String exportNo) {
        return find(exportNo).fileRef;
    }

    private void writeCsv(String fileName, ExportTaskPO po, List<Map<String, Object>> rows)
            throws IOException {
        Files.createDirectories(exportDir);
        StringBuilder builder = new StringBuilder("\uFEFF");
        // B6c-P3-2：水印统一带租户与操作人（08 §12.5），格式由 CsvExport 统一维护。
        builder.append(CsvExport.watermark(po.exportType, po.tenantId, po.createdBy,
                LocalDateTime.now())).append('\n');
        if (!rows.isEmpty()) {
            Map<String, Object> first = rows.get(0);
            builder.append(String.join(",", first.keySet())).append('\n');
            for (Map<String, Object> row : rows) {
                boolean firstColumn = true;
                for (String key : first.keySet()) {
                    if (!firstColumn) builder.append(',');
                    builder.append(CsvExport.escape(row.get(key)));
                    firstColumn = false;
                }
                builder.append('\n');
            }
        }
        Files.writeString(exportDir.resolve(fileName), builder.toString(), StandardCharsets.UTF_8);
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
