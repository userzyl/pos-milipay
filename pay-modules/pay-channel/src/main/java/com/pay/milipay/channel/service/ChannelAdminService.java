package com.pay.milipay.channel.service;

import java.time.LocalDateTime;
import java.util.List;

public interface ChannelAdminService {

    /**
     * 渠道视图（§4.10.1 列表列）。
     *
     * <p>前 7 个字段是 P2 既有契约，保持顺序不变，避免旧消费方按位构造；
     * 新增字段全部追加在后。serializes snake_case（全局配置）。</p>
     */
    public record ChannelView(Long id, String channelCode, String channelName, String channelType,
                              String coopLevel, String status, Integer sortNo,
                              String accessMode, Boolean adapterReady, long sourceCount,
                              long onlineSourceCount, Integer successRateBp, String apiVersion,
                              String certExpireDate, String maintainWindow, String merchantNo,
                              String channelStatus) {
    }

    /**
     * 号源视图。前 8 个字段为既有契约；其余为 §4.10.2/§4.10.3 列表列。
     * 服务商端视图只填前 8 个，且 null 字段不序列化（成本/凭证物理不出现）。
     */
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record SourceView(Long id, String sourceNo, String channelCode, String sourceName,
                             String ownerTenantId, String status, Long remainQuota, Integer healthScore,
                             String channelName, String spNo, String accessMode, String regionTag,
                             Long remainQuotaFen, String remainQuotaDisplay, Long singleLimitFen,
                             String singleLimitDisplay, Long dailyLimitFen, String dailyLimitDisplay,
                             Integer successRateBp, Integer unknownCount, Integer abnormalPending,
                             String certExpireDate,
                             @com.fasterxml.jackson.annotation.JsonProperty("cost_version")
                             String versionNo) {
    }

    /** M-04：渠道创建。新增字段可由旧调用方不传（按 coop_level 推导 access_mode）。 */
    public record CreateChannelCommand(String channelCode, String channelName, String channelType,
                                       String coopLevel, Integer sortNo, String remark,
                                       String accessMode, String merchantNo, String adapterImpl,
                                       String costVersion, String maintainWindow, String settleMode) {

        /** 兼容 P2 的 6 参调用。 */
        public CreateChannelCommand(String channelCode, String channelName, String channelType,
                                    String coopLevel, Integer sortNo, String remark) {
            this(channelCode, channelName, channelType, coopLevel, sortNo, remark,
                    null, null, null, null, null, null);
        }
    }

    /**
     * §4.10.1 编辑渠道命令：只允许名称/备注/维护窗口/默认成本版本；
     * 渠道编码/类型/适配器实现/接入模式若被改动则明确拒绝。
     */
    public record UpdateChannelCommand(String channelCode, String channelName, String remark,
                                       String maintainWindow, String defaultCostVersion,
                                       String channelType, String adapterImpl, String accessMode,
                                       String operator) {
    }

    /**
     * M-04/S01：号源创建命令。
     *
     * <p>{@code sourceNo} 可空——为空时系统生成；{@code costVersionRef}/{@code credentialRef}
     * 为 §4.4 上线四要素①④的登记引用。{@code spNo}/{@code regionTag}/{@code accessMode}
     * 对齐前端 §4.10.2 字段；{@code accessMode} DIRECT/TRANSIT 映射 upstream_type。</p>
     */
    public record CreateSourceCommand(String sourceNo, String channelCode, String sourceName,
                                      String ownerTenantId, String upstreamType,
                                      List<String> scenes, String costVersionRef,
                                      String credentialRef, String spNo, String regionTag,
                                      String accessMode) {

        /** 兼容 P2 的 8 参调用。 */
        public CreateSourceCommand(String sourceNo, String channelCode, String sourceName,
                                   String ownerTenantId, String upstreamType,
                                   List<String> scenes, String costVersionRef,
                                   String credentialRef) {
            this(sourceNo, channelCode, sourceName, ownerTenantId, upstreamType, scenes,
                    costVersionRef, credentialRef, null, null, null);
        }
    }

    /**
     * §4.10.2 编辑号源：允许名称/备注/成本版本/凭证引用/超时/重试/关单时长；
     * 归属服务商/渠道/通道商模式若被改动则明确拒绝（只能新建 + 迁移）。
     */
    public record UpdateSourceCommand(String sourceNo, String sourceName, String remark,
                                      String costVersionRef, String credentialRef,
                                      Integer timeoutMs, Integer retryTimes,
                                      Integer closeSeconds, String ownerTenantId,
                                      String channelCode, String upstreamType, String operator) {
    }

    /** §4.8 迁移发起命令。 */
    public record MigrateSourceCommand(String sourceNo, String targetSpNo, String reason,
                                       String initiator) {
    }

    /** 迁移单视图（返回给前端/运维）。 */
    public record SourceMigrationView(String migrationNo, String sourceNo, String channelCode,
                                      String fromOwnerTenantId, String fromSpNo, String targetSpNo,
                                      String initiator, String reason, LocalDateTime effectiveAt,
                                      Long affectedOrderCount, String status, String approver,
                                      LocalDateTime approvedAt, String channelReapplyStatus,
                                      String remark) {
    }

    /** §4.10.3 批量操作单条结果：如实返回成功/失败，不伪造"批量成功"。 */
    public record BatchResult(String sourceNo, boolean success, String message) {
    }

    /**
     * S01：号源创建结果——号源视图字段 + {@code readiness} 就绪自检缺项清单（M01 同口径）。
     */
    public record SourceCreateResult(Long id, String sourceNo, String channelCode,
                                     String sourceName, String ownerTenantId, String status,
                                     Long remainQuota, Integer healthScore,
                                     List<com.pay.milipay.channel.service.SourceReadinessService.ReadinessIssue> readiness) {
    }

    /**
     * §4.10.3 号源列表查询条件。全部可选；旧调用（只传 channel_code）保持兼容。
     *
     * @param sourceNo     号源编号精确
     * @param sourceName   名称模糊
     * @param spNo         服务商号模糊
     * @param ownerTenant  归属租户模糊
     * @param channelCode  渠道精确
     * @param status       状态精确
     * @param scene        场景（该号源已开通，含"未开通"由 status 维度另行表达）
     * @param quotaWarning 额度预警：剩余额度 &lt; 日限额 20%
     */
    public record SourceQuery(String sourceNo, String sourceName, String spNo, String ownerTenant,
                              String channelCode, String status, String scene,
                              Boolean quotaWarning) {
    }

    public ChannelView createChannel(CreateChannelCommand command);
    public ChannelView updateChannel(UpdateChannelCommand command);
    public SourceCreateResult createSource(CreateSourceCommand command);
    public SourceView updateSource(UpdateSourceCommand command);
    public List<ChannelView> channels();
    /** §4.10.1：渠道列表筛选（状态 / 接入模式 / 渠道名关键字）。 */
    public List<ChannelView> channels(String status, String accessMode, String keyword);
    public ChannelView channel(String channelCode);
    public SourceView source(String sourceNo);
    public List<SourceView> sources(String channelCode);
    public List<SourceView> sources(SourceQuery query);
    public List<SourceView> sourcesByOwner(String tenantId);
    public SourceView sourceForOwner(String tenantId, String sourceNo);
    public ChannelView changeChannelStatus(String channelCode, String targetStatus);
    public SourceView changeStatus(String sourceNo, String targetStatus);

    /** §4.10.2：状态流转附带原因，落 source_status_log。 */
    public SourceView changeStatus(String sourceNo, String targetStatus, String reason,
                                   String operator);

    /** §4.8：发起迁移（写迁移单，PENDING_APPROVAL）。 */
    public SourceMigrationView migrateSource(MigrateSourceCommand command);

    /** §4.8：审批通过后执行归属变更并写审计。 */
    public SourceMigrationView approveMigration(String migrationNo, String approver, String remark);

    /** §4.10.3：批量摘路由（写 route_disabled=1），逐条返回真实结果。 */
    public List<BatchResult> routeRemoveBatch(List<String> sourceNos, String reason,
                                              String operator);

    /** §4.10.3：批量通知负责人；通知服务不可用时如实返回失败。 */
    public List<BatchResult> notifyOwnersBatch(List<String> sourceNos, String message,
                                               String operator);
}
