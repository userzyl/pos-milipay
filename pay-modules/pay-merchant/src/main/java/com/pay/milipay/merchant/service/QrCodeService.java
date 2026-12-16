package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 收款码（§6.8）：固定码（绑门店）/ 动态码（短有效期）/ 批量生成与停用。
 *
 * <p>停用即时生效；消费者扫码端据此给出明确提示。二维码编号不可改，换绑只能新建。</p>
 */
public interface QrCodeService {

    /** 收款码视图（前端 MchQrCode）。 */
    record QrCodeView(String qrNo, String qrType, String storeNo, String storeName,
                      String terminalNo, String amountMode, String status, Integer scanCount30d,
                      LocalDateTime createdAt) {
    }

    /** 生成入参：type=FIXED/DYNAMIC；固定码必须绑门店。 */
    record GenerateCommand(String tenantId, String mchNo, String storeNo, String terminalNo,
                           String qrType, String amountMode, String operator) {
    }

    List<QrCodeView> list(String tenantId, String mchNo, String storeNo);

    QrCodeView generate(GenerateCommand command);

    QrCodeView disable(String tenantId, String mchNo, String qrNo, String operator);
}
