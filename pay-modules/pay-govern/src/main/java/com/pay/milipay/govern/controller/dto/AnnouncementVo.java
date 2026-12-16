package com.pay.milipay.govern.controller.dto;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.govern.repository.model.AnnouncementPO;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/** AnnouncementPO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 AnnouncementPO。 */
@Schema(name = "AnnouncementPO")
public class AnnouncementVo {

    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String annNo;
    public String scope;
    public String tenantId;
    public String title;
    public String contentRef;
    public LocalDateTime publishAt;
    public LocalDateTime expireAt;
    public String status;

    public static AnnouncementVo of(AnnouncementPO src) {
        if (src == null) {
            return null;
        }
        AnnouncementVo v = new AnnouncementVo();
        v.id = src.id;
        v.version = src.version;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.annNo = src.annNo;
        v.scope = src.scope;
        v.tenantId = src.tenantId;
        v.title = src.title;
        v.contentRef = src.contentRef;
        v.publishAt = src.publishAt;
        v.expireAt = src.expireAt;
        v.status = src.status;
        return v;
    }

    /** 端侧只暴露公告正文所需字段，不返回平台操作人与治理字段。 */
    public static AnnouncementVo publicView(AnnouncementPO src) {
        if (src == null) {
            return null;
        }
        AnnouncementVo v = new AnnouncementVo();
        v.annNo = src.annNo;
        v.scope = src.scope;
        v.title = src.title;
        v.contentRef = src.contentRef;
        v.publishAt = src.publishAt;
        v.expireAt = src.expireAt;
        return v;
    }

    public static List<AnnouncementVo> ofList(List<AnnouncementPO> src) {
        return src == null ? List.of() : src.stream().map(AnnouncementVo::of).toList();
    }

    public static List<AnnouncementVo> publicList(List<AnnouncementPO> src) {
        return src == null ? List.of() : src.stream().map(AnnouncementVo::publicView).toList();
    }

    public static PageResult<AnnouncementVo> ofPage(PageResult<AnnouncementPO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
