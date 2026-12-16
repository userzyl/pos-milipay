package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * export_audit（26 T-112；V54 增 purpose / filter_snapshot / file_hash / download_count）。
 *
 * <p>§3.12.3 要求导出审计记录"操作人、时间、筛选条件、行数、文件哈希、下载次数"，
 * 这几项是复现与追责的唯一依据，缺一项就无法回答"这份文件是谁为什么导出的"。</p>
 */
@TableName("export_audit")
public class ExportAuditPO {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public String auditNo;
    public String exportNo;
    public String operator;
    public String clientIp;
    public String scope;
    /** 导出用途（§15.6.1 强制项）。 */
    public String purpose;
    /** 筛选条件快照（JSON），便于按同一条件复现。 */
    public String filterSnapshot;
    /** 文件 SHA-256；失败为空。 */
    public String fileHash;
    /** 下载次数（二次下载被计数）。 */
    public Integer downloadCount;
    public Integer rowCnt;
    /** 失败原因（成功为空；B6A-P3-3）。 */
    public String failReason;
    /** V20261213300000：导出数据域租户（平台全量为空）。 */
    public String tenantId;
    public LocalDateTime createdAt;
}
