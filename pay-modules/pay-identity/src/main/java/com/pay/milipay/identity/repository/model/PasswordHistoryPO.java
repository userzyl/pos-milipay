package com.pay.milipay.identity.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** {@code password_history}（V58 / §3.11.5）：最近 N 次密码哈希，只增不改。 */
@TableName("password_history")
public class PasswordHistoryPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public LocalDateTime createdAt;

    public String tenantId;
    public String userNo;
    public String passwordHash;
    public String setBy;
    public String reason;
}
