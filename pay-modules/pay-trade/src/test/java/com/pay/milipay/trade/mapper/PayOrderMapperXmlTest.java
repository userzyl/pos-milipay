package com.pay.milipay.trade.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

/**
 * §9.9：交易记录管理面 search/searchCount 的 XML 必须能被 MyBatis 解析，
 * 且 namespace 与 Mapper 接口一致（运行期由 boot mapper-locations 加载）。
 */
class PayOrderMapperXmlTest {

    @Test
    void searchStatementsParsedFromMapperXml() throws Exception {
        Configuration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        assistant.setCurrentNamespace(PayOrderMapper.class.getName());
        TableInfoHelper.initTableInfo(assistant,
                com.pay.milipay.trade.repository.model.PayOrderPO.class);
        configuration.addMapper(PayOrderMapper.class);

        String resource = "mapper/trade/PayOrderMapper.xml";
        try (java.io.InputStream in = Resources.getResourceAsStream(resource)) {
            new XMLMapperBuilder(in, configuration, resource,
                    configuration.getSqlFragments()).parse();
        }

        assertThat(configuration.hasStatement(
                "com.pay.milipay.trade.mapper.PayOrderMapper.search")).isTrue();
        assertThat(configuration.hasStatement(
                "com.pay.milipay.trade.mapper.PayOrderMapper.searchCount")).isTrue();
    }
}
