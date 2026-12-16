package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * S04 / §6.12 商户资质台账（一证一档）：有有效期、有版本、会过期、影响可交易能力。
 *
 * <p>最小闭环（09 §9.4 ⑤）：台账登记/换证（CRUD 的 C+R，U/D 不提供——
 * 禁止物理删除，换证走新版本）、到期巡检（30/7 天预警、到期置 EXPIRED）、
 * 商户详情展示（list）。§6.12 其余要求（类目必备性联动、渠道状态回写一致性、
 * 年检周期等）见 S04 修复报告"未做清单"。</p>
 */
public interface MerchantQualificationService {

    /** 资质视图：证件号只回显密文态存在性 + 后 4 位，明文永不外泄（§3.12）。 */
    record QualificationView(Long id, String qualId, String tenantId, String mchNo, String spNo,
                             String qualType, String certName, boolean certNoPresent,
                             String certNoTail, LocalDateTime effectiveFrom,
                             LocalDateTime expireAt, String issuer, String mediaRef,
                             String status, String rejectReason, Integer versionNo,
                             String channelCodes, String remark) {
    }

    /** 登记命令：certNo 明文只在事务内加密，不落日志。 */
    record CreateCommand(String tenantId, String mchNo, String spNo, String qualType,
                         String certName, String certNo, LocalDateTime effectiveFrom,
                         LocalDateTime expireAt, String issuer, String mediaRef,
                         String channelCodes, String remark, String operator) {
    }

    /**
     * 登记资质（换证 = 同类型 version_no 递增新行，旧版本置 RETIRED 保留）。
     * 材料一致性（§6.12.4）：证件号/名称必须与 KYC 一致的校验由下一批次簇接 KYC 后启用。
     */
    QualificationView create(CreateCommand command);

    /** 商户资质清单（商户详情展示 §6.11.2；RETIRED/EXPIRED 历史版本一并返回）。 */
    List<QualificationView> list(String tenantId, String mchNo);

    /**
     * 到期巡检（T-QUALIFICATION-EXPIRE）：30/15/7 天到期告警（AlertApi，existsOpen 防刷屏）；
     * 已到期 APPROVED/PENDING 资质置 EXPIRED 并告警。返回处理条数。
     */
    int expirePatrol(LocalDateTime now);

    /** 39 号清单遗留（§6.12 ③）：到期统计视图——窗口内到期商户数 = 清单条数（按商户去重）。 */
    record ExpiringView(int days, List<ExpiringMerchant> merchants) {

        /** 窗口内将到期资质的商户数（去重后）。 */
        public int merchantCount() {
            return merchants == null ? 0 : merchants.size();
        }
    }

    /** 窗口内单商户到期概况：到期资质数 + 最早到期时间（按最早到期升序展示）。 */
    record ExpiringMerchant(String tenantId, String mchNo, int expiringCount,
                            LocalDateTime earliestExpireAt) {
    }

    /**
     * 到期统计（GET /v1/admin/mch/qualification-expiring?days=30）：
     * 统计 days 天内将到期的现行资质（PENDING/APPROVED），按商户去重返回清单。
     */
    ExpiringView expiring(int days, LocalDateTime now);

    // =====================================================================
    // §6.12 资质台账补全（/v1/admin/qualifications/* 与 /v1/mch/qualifications）
    //
    // 与既有 create/list 的差异：
    //   * 状态流转补齐 PENDING → APPROVED / REJECTED（驳回原因必填）；
    //   * 材料必填校验（证件号/有效期起止/发证机关/扫描件）；
    //   * 材料一致性（证件名称/法人）与 KYC 比对，不一致指出冲突字段；
    //   * 类目 ↔ 必备资质联动闸门（缺件/过期拒绝开通）；
    //   * 年检提醒周期字段。
    // =====================================================================

    /** 前端 QualificationRow / MchQualification 结构（证号只回显掩码尾部）。 */
    record QualificationDetail(String qualNo, String tenantId, String mchNo, String mchName,
                               String qualType, String qualName, String certNo, String issuer,
                               LocalDateTime validFrom, LocalDateTime validTo, String annualCheck,
                               String status, Integer version, boolean categoryRequired,
                               String channelStatus, String fileRef, String rejectReason) {
    }

    /** 提交命令：material 必填（扫描件对象存储引用）。 */
    record SubmitCommand(String tenantId, String mchNo, String qualType, String certNo,
                         String issuer, LocalDateTime validFrom, LocalDateTime validTo,
                         String qualName, String mediaRef, String annualCheck,
                         String operator) {
    }

    /** 类目开通闸门结果：缺件与过期分开给，合并会让商户不知道补哪张证。 */
    record CategoryGateView(String categoryCode, String categoryName, boolean openable,
                            List<String> missing, List<String> expired) {
    }

    /** 资质审核提交（材料必填 + KYC 一致性校验）。 */
    QualificationDetail submit(SubmitCommand command);

    /** 平台侧全量台账：status 支持 PENDING/APPROVED/REJECTED/EXPIRED 及前端语义值。 */
    List<QualificationDetail> listAll(String status, String keyword);

    /** 审核通过：PENDING → APPROVED。 */
    QualificationDetail approve(String qualNo, String reviewer);

    /** 审核驳回：PENDING → REJECTED，理由必填。 */
    QualificationDetail reject(String qualNo, String reason, String reviewer);

    /** 类目资质联动闸门：缺件/过期拒绝开通类目（存量交易不受影响）。 */
    List<CategoryGateView> categoryGates(String tenantId, String mchNo);

    /** 商户端只读资质清单（含年检/渠道状态；证号掩码）。 */
    List<QualificationDetail> listDetails(String tenantId, String mchNo);

    /**
     * 按商户号解析租户（前端提交只带 mch_no 时使用）；商户不存在返回 404。
     * 放在服务层，控制器不直接依赖持久层（架构约束）。
     */
    String resolveTenant(String tenantId, String mchNo);
}
