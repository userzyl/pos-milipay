package com.pay.milipay.recon.service.impl;

import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.service.*;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.repository.model.ReconFilePO;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.ReconFileRepository;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 对账域只读查询（P2-11 管理接口）。 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconQueryServiceImpl implements ReconQueryService {
    private final ReconBatchRepository batchMapper;
    private final ReconDiffRepository diffMapper;
    private final ReconFileRepository fileMapper;

    public ReconQueryServiceImpl(ReconBatchRepository batchMapper, ReconDiffRepository diffMapper,
                             ReconFileRepository fileMapper) {
        this.batchMapper = batchMapper;
        this.diffMapper = diffMapper;
        this.fileMapper = fileMapper;
    }

    public List<ReconBatchPO> batches() {
        return batchMapper.selectList(new Query<ReconBatchPO>().orderByDesc("id"));
    }

    public List<ReconDiffPO> diffs(String status) {
        Query<ReconDiffPO> q = new Query<ReconDiffPO>().orderByDesc("id");
        if (status != null && !status.isBlank()) q.eq("status", status);
        return diffMapper.selectList(q);
    }

    public List<ReconFilePO> files() {
        return fileMapper.selectList(new Query<ReconFilePO>().orderByDesc("id"));
    }
}
