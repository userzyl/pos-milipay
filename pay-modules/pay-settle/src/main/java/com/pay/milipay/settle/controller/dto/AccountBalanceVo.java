package com.pay.milipay.settle.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.settle.repository.model.AccountBalancePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.time.LocalDateTime;

/** AccountBalancePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 AccountBalancePO。 */
@Schema(name = "AccountBalancePO")
public class AccountBalanceVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String accountNo;
    public String tenantId;
    public String accountType;
    public String currency;
    public Long balance;
    public Long available;
    public Long frozen;
    public Long inTransit;
    public String lastFlowNo;
    public LocalDateTime lastCheckAt;

    public static AccountBalanceVo of(AccountBalancePO src) {
        if (src == null) {
            return null;
        }
        AccountBalanceVo v = new AccountBalanceVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.accountNo = src.accountNo;
        v.tenantId = src.tenantId;
        v.accountType = src.accountType;
        v.currency = src.currency;
        v.balance = src.balance;
        v.available = src.available;
        v.frozen = src.frozen;
        v.inTransit = src.inTransit;
        v.lastFlowNo = src.lastFlowNo;
        v.lastCheckAt = src.lastCheckAt;
        return v;
    }

    public static List<AccountBalanceVo> ofList(List<AccountBalancePO> src) {
        return src == null ? List.of() : src.stream().map(AccountBalanceVo::of).toList();
    }

    public static PageResult<AccountBalanceVo> ofPage(PageResult<AccountBalancePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
