package com.pay.milipay.risk.service;

import com.pay.milipay.risk.service.impl.EvidencePackageServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.risk.repository.model.EvidencePackagePO;
import com.pay.milipay.risk.repository.EvidencePackageRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EvidencePackageServiceTest {

    @Mock
    private EvidencePackageRepository packageMapper;

    private EvidencePackageService service() {
        return new EvidencePackageServiceImpl(packageMapper, "RISK_COMPLIANCE,PLATFORM_ADMIN");
    }

    private EvidencePackageService.GenerateCommand command(List<String> roles) {
        return new EvidencePackageService.GenerateCommand("T0001", "LH001", "交易+日志",
                120, "minio://evidence/1.zip", "a".repeat(64), "U0001", "U0002", "监管问询", roles);
    }

    @Test
    void non_whitelisted_role_cannot_generate() {
        assertThatThrownBy(() -> service().generate(command(List.of("OPERATOR"))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("岗位");
    }

    @Test
    void whitelisted_role_generates_fixed_hash_record() {
        EvidencePackagePO saved = service().generate(command(List.of("RISK_COMPLIANCE")));

        assertThat(saved.fileHash).hasSize(64);
        assertThat(saved.approvedBy).isEqualTo("U0002");
        verify(packageMapper).insert(any(EvidencePackagePO.class));
    }

    @Test
    void missing_approval_is_rejected() {
        assertThatThrownBy(() -> service().generate(new EvidencePackageService.GenerateCommand(
                "T0001", null, "范围", 1, "ref", "hash", "U0001", null, "用途",
                List.of("PLATFORM_ADMIN"))))
                .isInstanceOf(BizException.class);
    }
}
