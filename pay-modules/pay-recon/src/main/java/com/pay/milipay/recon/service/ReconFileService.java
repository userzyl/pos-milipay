package com.pay.milipay.recon.service;

import com.pay.milipay.recon.repository.model.ReconFilePO;
import java.time.LocalDate;
import java.util.List;

public interface ReconFileService {

    public record ParseResult(ReconFilePO file, List<ReconService.Line> lines) {
    }
    public ParseResult pullAndParse(String channelCode, LocalDate settleDate, String url, String fileName);
    public ParseResult registerAndParse(String channelCode, LocalDate settleDate, String fileName, String content);
}
