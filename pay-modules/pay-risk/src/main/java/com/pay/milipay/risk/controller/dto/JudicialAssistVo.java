package com.pay.milipay.risk.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.risk.repository.model.JudicialAssistPO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** JudicialAssistPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 JudicialAssistPO。 */
@Schema(name = "JudicialAssistPO")
public class JudicialAssistVo {

    public Long id;
    public Integer version;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String assistNo;
    public String holdNo;
    public String requester;
    public String docRef;
    public String scope;
    public java.time.LocalDateTime executedAt;
    public String executor1;
    public String executor2;
    public String result;
    public String recordRef;

    public static JudicialAssistVo of(JudicialAssistPO src) {
        if (src == null) {
            return null;
        }
        JudicialAssistVo v = new JudicialAssistVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.assistNo = src.assistNo;
        v.holdNo = src.holdNo;
        v.requester = src.requester;
        v.docRef = src.docRef;
        v.scope = src.scope;
        v.executedAt = src.executedAt;
        v.executor1 = src.executor1;
        v.executor2 = src.executor2;
        v.result = src.result;
        v.recordRef = src.recordRef;
        return v;
    }

    public static List<JudicialAssistVo> ofList(List<JudicialAssistPO> src) {
        return src == null ? List.of() : src.stream().map(JudicialAssistVo::of).toList();
    }

    public static PageResult<JudicialAssistVo> ofPage(PageResult<JudicialAssistPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
