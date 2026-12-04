package com.pay.milipay.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.risk.entity.JudicialAssistPO;
import com.pay.milipay.risk.mapper.JudicialAssistMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 司法协查登记与执行（01/19 §8.3，26 T-92）。
 *
 * <p>未登记文号不得执行；执行必须两名不同人员在场并记录结果。协查以取证包交付，
 * 交付后登记签收信息。执行记录不删除。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class JudicialAssistService {

    private final JudicialAssistMapper assistMapper;

    public JudicialAssistService(JudicialAssistMapper assistMapper) {
        this.assistMapper = assistMapper;
    }

    public record RegisterCommand(String holdNo, String requester, String docRef, String scope) {
    }

    public record ExecuteCommand(String executor1, String executor2, String result, String recordRef) {
    }

    /**
     * 登记协查请求。
     *
     * @param command 登记命令；docRef 为文书编号，缺失直接拒绝
     * @return 协查记录
     */
    public JudicialAssistPO register(RegisterCommand command) {
        if (command == null || isBlank(command.requester()) || isBlank(command.docRef())
                || isBlank(command.scope())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "协查登记必须提供请求方、文书编号与范围");
        }
        JudicialAssistPO po = new JudicialAssistPO();
        po.assistNo = "JA" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.holdNo = command.holdNo();
        po.requester = command.requester();
        po.docRef = command.docRef();
        po.scope = command.scope();
        assistMapper.insert(po);
        return po;
    }

    /**
     * 记录执行结果。两名执行人必须非空且不同人；重复执行按幂等返回原记录。
     *
     * @param assistNo 协查号
     * @param command  执行信息
     * @return 执行后的记录
     */
    public JudicialAssistPO execute(String assistNo, ExecuteCommand command) {
        if (isBlank(assistNo) || command == null || isBlank(command.executor1())
                || isBlank(command.executor2()) || isBlank(command.result())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "执行必须记录两名执行人与结果");
        }
        if (command.executor1().trim().equalsIgnoreCase(command.executor2().trim())) {
            // 双人在场是制度要求，同一人不得充当两人
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "执行人不得为同一人");
        }
        JudicialAssistPO po = assistMapper.selectOne(new QueryWrapper<JudicialAssistPO>()
                .eq("assist_no", assistNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        if (po.executedAt != null) {
            return po;
        }
        po.executedAt = LocalDateTime.now();
        po.executor1 = command.executor1();
        po.executor2 = command.executor2();
        po.result = command.result();
        po.recordRef = command.recordRef();
        assistMapper.updateById(po);
        return po;
    }

    public List<JudicialAssistPO> list(String holdNo) {
        QueryWrapper<JudicialAssistPO> query = new QueryWrapper<JudicialAssistPO>()
                .orderByDesc("created_at");
        if (!isBlank(holdNo)) {
            query.eq("hold_no", holdNo);
        }
        return assistMapper.selectList(query);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
