package com.pay.milipay.recon.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.recon.entity.ReconBatchPO;
import com.pay.milipay.recon.entity.ReconDiffPO;
import com.pay.milipay.recon.entity.ReconFilePO;
import com.pay.milipay.recon.mapper.ReconBatchMapper;
import com.pay.milipay.recon.mapper.ReconDiffMapper;
import com.pay.milipay.recon.mapper.ReconFileMapper;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 对账域只读查询（P2-11 管理接口）。 */
@Service
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconQueryService {
    private final ReconBatchMapper batchMapper;
    private final ReconDiffMapper diffMapper;
    private final ReconFileMapper fileMapper;

    public ReconQueryService(ReconBatchMapper batchMapper, ReconDiffMapper diffMapper,
                             ReconFileMapper fileMapper) {
        this.batchMapper = batchMapper;
        this.diffMapper = diffMapper;
        this.fileMapper = fileMapper;
    }

    public List<ReconBatchPO> batches() {
        return batchMapper.selectList(new QueryWrapper<ReconBatchPO>().orderByDesc("id"));
    }

    public List<ReconDiffPO> diffs(String status) {
        QueryWrapper<ReconDiffPO> q = new QueryWrapper<ReconDiffPO>().orderByDesc("id");
        if (status != null && !status.isBlank()) q.eq("status", status);
        return diffMapper.selectList(q);
    }

    public List<ReconFilePO> files() {
        return fileMapper.selectList(new QueryWrapper<ReconFilePO>().orderByDesc("id"));
    }
}
