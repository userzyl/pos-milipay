package com.pay.milipay.govern.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** export_task（26 T-111；V55 增幂等/哈希/有效期/下载计数）。文件引用只存相对文件名，不存绝对路径。 */
@TableName("export_task")
public class ExportTaskPO {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String updatedBy;
    public String traceId;
    public String exportNo;
    public String tenantId;
    public String exportType;
    public String filterJson;
    /** 幂等键：筛选条件 + 操作人 + 5 分钟窗口；同键返回同一任务（§3.12.3 幂等）。 */
    public String idempotencyKey;
    /** 导出用途（§15.6.1 强制项）。 */
    public String purpose;
    public Integer rowCnt;
    public String fileRef;
    /** 文件 SHA-256，证明下载的这份就是当时导出的那份。 */
    public String fileHash;
    /** 下载链接有效期（默认 7 天）；过期需重新导出。 */
    public LocalDateTime expireAt;
    /** 下载次数；二次下载被计数。 */
    public Integer downloadCount;
    public String status;
    public String createdBy;
    public LocalDateTime finishedAt;
}
