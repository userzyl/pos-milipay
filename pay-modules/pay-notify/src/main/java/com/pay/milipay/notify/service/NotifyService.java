package com.pay.milipay.notify.service;

import com.pay.milipay.contracts.notify.NotifyApi;
import com.pay.milipay.contracts.notify.NotifyApi.NotifyEvent;
import com.pay.milipay.notify.repository.model.OutboxMessagePO;
import java.util.List;
import java.util.Map;

public interface NotifyService extends NotifyApi {

    public String publish(NotifyEvent event);
    public int dispatchDue(int limit);

    /** 投递结果：成功/失败/死信条数，失败原因由执行器写进执行摘要。 */
    record DispatchOutcome(int total, int published, int failed, int dead) {
    }

    /**
     * T-24/T-25：按聚合类型投递到 Webhook（可排除短信/邮件/推送通道消息）。
     *
     * @param aggregateType       聚合类型；为空表示不限定
     * @param excludeChannelTypes true 时排除 SMS/EMAIL/PUSH（只走商户回调）
     */
    DispatchOutcome dispatchDueFor(String aggregateType, boolean excludeChannelTypes, int limit);

    /**
     * T-26/T-27：投递短信/推送等通道消息。通道未配置时<b>不伪造成功</b>，
     * 返回 failed=队列积压数并由执行器标记失败原因。
     */
    DispatchOutcome dispatchChannel(String channelCode, int limit);

    /** 通道是否已配置（短信/推送无凭据时必须返回 false）。 */
    boolean channelConfigured(String channelCode);

    public void unsubscribe(String tenantId, String endpointNo);
    public void subscribe(String tenantId, String endpointNo);
    public String sendInbox(String tenantId, String title, String content);
    public String sendEmail(String tenantId, String to, String subject, String template, java.util.Map<String, String> params);
    public String sendSms(String tenantId, String mobile, String template, java.util.Map<String, String> params);
    public List<OutboxMessagePO> inbox(String tenantId, int limit);
    public String resend(String messageNo);
    public List<OutboxMessagePO> list(String status);
}
