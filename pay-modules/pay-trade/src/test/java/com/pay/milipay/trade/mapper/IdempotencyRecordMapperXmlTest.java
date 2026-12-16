package com.pay.milipay.trade.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

/**
 * P1-12：tryAdvanceAttempt 的 XML 必须随 Mapper 接口注册生效——
 * 用 MyBatis 配置注册接口，验证同包路径 XML 被自动加载（运行期不依赖 boot 的 mapperLocations）。
 */
class IdempotencyRecordMapperXmlTest {

    @Test
    void tryAdvanceAttemptStatementLoadedWithInterface() throws Exception {
        Configuration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        assistant.setCurrentNamespace(IdempotencyRecordMapper.class.getName());
        TableInfoHelper.initTableInfo(assistant, com.pay.milipay.trade.repository.model.IdempotencyRecordPO.class);
        configuration.addMapper(IdempotencyRecordMapper.class);

        assertThat(configuration.hasStatement(
                "com.pay.milipay.trade.mapper.IdempotencyRecordMapper.tryAdvanceAttempt"))
                .as("tryAdvanceAttempt 必须来自同包路径 XML 随接口注册加载")
                .isTrue();
    }
}
