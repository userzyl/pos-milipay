package com.pay.milipay.merchant;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.merchant.platform.mapper.GuaranteeFlowMapper;
import org.junit.jupiter.api.Test;

/**
 * FIN-09 回归：guarantee_flow 在平台库，Mapper 必须留在 platform.mapper；
 * 放回 merchant.mapper 会被租户会话扫描，真实库写入失败。
 */
class GuaranteeFlowMapperRoutingTest {

    @Test
    void guarantee_flow_mapper_is_scanned_by_platform_session() {
        assertThat(GuaranteeFlowMapper.class.getPackageName())
                .isEqualTo("com.pay.milipay.merchant.platform.mapper");
    }
}
