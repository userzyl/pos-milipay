package com.pay.milipay.risk.service;

import com.pay.milipay.risk.repository.model.JudicialAssistPO;
import java.util.List;

public interface JudicialAssistService {

    public record RegisterCommand(String holdNo, String requester, String docRef, String scope) {
    }
    public record ExecuteCommand(String executor1, String executor2, String result, String recordRef) {
    }
    public JudicialAssistPO register(RegisterCommand command);
    public JudicialAssistPO execute(String assistNo, ExecuteCommand command);
    public List<JudicialAssistPO> list(String holdNo);
}
