package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.QrCodeRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.StoreRepository;
import com.pay.milipay.merchant.repository.model.QrCodePO;
import com.pay.milipay.merchant.repository.model.StorePO;
import com.pay.milipay.merchant.service.QrCodeService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 收款码实现（§6.8，租户库 v20 加列）。
 *
 * <p>编号语义：固定码 {@code QR-FIX-<storeNo>}（绑门店，重复生成返回同一张），
 * 动态码 {@code QR-DYN-<timestamp><rand>}（短有效期，落库 status=ACTIVE）。
 * 停用即时生效且幂等；不做物理删除。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class QrCodeServiceImpl implements QrCodeService {

    private final QrCodeRepository qrRepository;
    private final StoreRepository storeRepository;

    public QrCodeServiceImpl(QrCodeRepository qrRepository, StoreRepository storeRepository) {
        this.qrRepository = qrRepository;
        this.storeRepository = storeRepository;
    }

    @Override
    public List<QrCodeView> list(String tenantId, String mchNo, String storeNo) {
        Query<QrCodePO> query = new Query<QrCodePO>().eq("tenant_id", tenantId).eq("mch_no", mchNo);
        if (storeNo != null && !storeNo.isBlank()) {
            query.eq("store_no", storeNo);
        }
        List<QrCodeView> result = new ArrayList<>();
        for (QrCodePO po : qrRepository.selectList(query.orderByDesc("id"))) {
            result.add(toView(po));
        }
        return result;
    }

    @Override
    @Transactional
    public QrCodeView generate(GenerateCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String type = command.qrType() == null ? "FIXED"
                : command.qrType().trim().toUpperCase(java.util.Locale.ROOT);
        boolean fixed = "FIXED".equals(type) || "STORE_FIXED".equals(type);
        String storeNo = command.storeNo();
        if (fixed && isBlank(storeNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "固定收款码必须绑定门店");
        }
        if (fixed) {
            StorePO store = storeRepository.selectOne(new Query<StorePO>()
                    .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo())
                    .eq("store_no", storeNo).last("LIMIT 1"));
            if (store == null) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "门店不存在或不属于该商户");
            }
            QrCodePO existing = qrRepository.selectOne(new Query<QrCodePO>()
                    .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo())
                    .eq("store_no", storeNo).eq("qr_type", "STORE_FIXED").last("LIMIT 1"));
            if (existing != null) {
                return toView(existing);
            }
        }
        QrCodePO po = new QrCodePO();
        LocalDateTime now = LocalDateTime.now();
        po.version = 0;
        po.createdAt = now;
        po.updatedAt = now;
        po.createdBy = isBlank(command.operator()) ? "system" : command.operator();
        po.tenantId = command.tenantId();
        po.mchNo = command.mchNo();
        po.storeNo = storeNo;
        po.qrType = fixed ? "STORE_FIXED" : "DYNAMIC";
        po.terminalNo = command.terminalNo();
        po.amountMode = isBlank(command.amountMode())
                ? (fixed ? "FIXED_OPEN" : "INPUT_AMOUNT")
                : command.amountMode().trim().toUpperCase(java.util.Locale.ROOT);
        po.qrNo = fixed ? "QR-FIX-" + storeNo
                : "QR-DYN-" + now.format(java.time.format.DateTimeFormatter
                        .ofPattern("yyyyMMddHHmmss"))
                        + UUID.randomUUID().toString().substring(0, 4).toUpperCase(java.util.Locale.ROOT);
        po.payloadRef = "mch:" + command.mchNo() + ";store:" + (storeNo == null ? "" : storeNo)
                + ";terminal:" + (command.terminalNo() == null ? "" : command.terminalNo());
        po.status = "ACTIVE";
        po.scanCount30d = 0;
        qrRepository.insert(po);
        return toView(po);
    }

    @Override
    @Transactional
    public QrCodeView disable(String tenantId, String mchNo, String qrNo, String operator) {
        QrCodePO po = qrRepository.selectOne(new Query<QrCodePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).eq("qr_no", qrNo)
                .last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "收款码不存在");
        }
        // 停用即时生效且幂等；不删除记录，保留可追溯。
        if (!"DISABLED".equals(po.status)) {
            po.status = "DISABLED";
            po.disabledAt = LocalDateTime.now();
            po.updatedAt = LocalDateTime.now();
            po.updatedBy = isBlank(operator) ? "system" : operator;
            po.version = po.version == null ? 1 : po.version + 1;
            qrRepository.updateById(po);
        }
        return toView(po);
    }

    private QrCodeView toView(QrCodePO po) {
        String storeName = null;
        if (!isBlank(po.storeNo)) {
            StorePO store = storeRepository.selectOne(new Query<StorePO>()
                    .eq("tenant_id", po.tenantId).eq("store_no", po.storeNo).last("LIMIT 1"));
            storeName = store == null ? null : store.storeName;
        }
        return new QrCodeView(po.qrNo, po.qrType, po.storeNo, storeName, po.terminalNo,
                po.amountMode, po.status, po.scanCount30d, po.createdAt);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
