package com.pay.milipay.recon.service;

import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.repository.model.ReconFilePO;
import java.util.List;

public interface ReconQueryService {

    public List<ReconBatchPO> batches();
    public List<ReconDiffPO> diffs(String status);
    public List<ReconFilePO> files();
}
