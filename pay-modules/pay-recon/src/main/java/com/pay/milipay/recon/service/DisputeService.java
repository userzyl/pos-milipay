package com.pay.milipay.recon.service;

import com.pay.milipay.recon.repository.model.ReconDisputeCasePO;
import java.util.List;

/**
 * S08 / §9.8 争议与拒付（先冻、后证、再定）。
 *
 * <p>冻结走 {@code AccountFreezeApi}（幂等键 DP-FZ:{caseNo}），裁定赢则释放
 * （DP-RL:{caseNo}），输则生成调账扣款单（走既有双人复核链路，不在本服务内直接扣钱）。</p>
 */
public interface DisputeService {

    record CreateCommand(String tenantId, String caseType, String payNo, String sourceRef,
                         String operator) {
    }

    record FreezeCommand(String tenantId, String caseNo, String mchNo, long amountFen,
                         String operator) {
    }

    record EvidenceCommand(String tenantId, String caseNo, String evidenceRef, String operator) {
    }

    record AdjudicateCommand(String tenantId, String caseNo, boolean win, String conclusion,
                             String operator) {
    }

    ReconDisputeCasePO create(CreateCommand command);

    ReconDisputeCasePO freeze(FreezeCommand command);

    ReconDisputeCasePO evidence(EvidenceCommand command);

    ReconDisputeCasePO adjudicate(AdjudicateCommand command);

    ReconDisputeCasePO find(String tenantId, String caseNo);

    List<ReconDisputeCasePO> list(String tenantId, String status);
}
