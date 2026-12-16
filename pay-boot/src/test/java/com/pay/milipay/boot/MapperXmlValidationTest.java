package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/** B4B-R4-P1-2：构建期全量解析所有 mapper XML，防止 DTD/resultType/script 问题漏到运行期。 */
class MapperXmlValidationTest {

    @Test
    void allMapperXmlParseWithMybatis() throws Exception {
        Resource[] resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:mapper/**/*.xml");
        assertThat(resources).isNotEmpty();
        Configuration configuration = new Configuration();
        for (Resource resource : resources) {
            try (var input = resource.getInputStream()) {
                new XMLMapperBuilder(input, configuration, resource.getFilename(),
                        configuration.getSqlFragments()).parse();
            }
        }
        List<String> statements = configuration.getMappedStatementNames().stream()
                .filter(name -> name.contains(".")).toList();
        assertThat(statements).isNotEmpty();
        assertThat(configuration.hasStatement(
                "com.pay.milipay.identity.mapper.IdentityMapper.findTenantIdByCode")).isTrue();
        assertThat(configuration.hasStatement(
                "com.pay.milipay.identity.mapper.IdentityMapper.findAccountPage")).isTrue();
    }
}
