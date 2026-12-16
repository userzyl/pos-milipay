package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * agent_profit_rule 持久化对象（§5.7.4 代理分润链，租户库 v20）。
 *
 * <p>挂公司层（tenant + sp_no），不挂号源层；第 4 级提交即拒绝；
 * 新版本只新增行，旧版本置 EXPIRED 保留可审计。</p>
 */
@TableName("agent_profit_rule")
public class AgentProfitRulePO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;

    /** 服务商租户。 */
    public String tenantId;

    /** 服务商编号。 */
    public String spNo;

    /** 代理 / 推广员编号。 */
    public String agentNo;

    /** 代理名称（展示快照）。 */
    public String agentName;

    /** 2 / 3 级。 */
    public Integer level;

    /** 上级代理；空表示上级为服务商。 */
    public String parentAgentNo;

    /** AGENT / PROMOTER。 */
    public String kind;

    /** 分润比例（bp）。 */
    public Integer profitBp;

    /** 推广员计酬规则。 */
    public String rewardRule;

    /** 业务版本号。 */
    public String ruleVersion;

    /** 生效时间。 */
    public LocalDateTime effectiveFrom;

    /** EFFECTIVE / EXPIRED。 */
    public String status;
}
