package com.pay.milipay.reverse.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * F13：退款链路租户谓词门禁（09 §7.13）。
 *
 * <p>退款按 {@code refund_no}/{@code pay_no} 读写，必须带 {@code tenant_id} 谓词；
 * 本测试对 mapper.xml 做静态断言，防止后续新增 SQL 时漏带租户条件。</p>
 */
class RefundOrderMapperXmlTest {

    @Test
    void every_refund_sql_carries_tenant_predicate() throws Exception {
        try (InputStream in = getClass().getResourceAsStream(
                "/mapper/reverse/RefundOrderMapper.xml")) {
            assertThat(in).as("RefundOrderMapper.xml 必须存在").isNotNull();
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd",
                    false);
            var document = factory.newDocumentBuilder().parse(in);
            NodeList statements = document.getElementsByTagName("select");
            assertThat(statements.getLength()).isGreaterThan(0);
            for (int i = 0; i < statements.getLength(); i++) {
                Element statement = (Element) statements.item(i);
                assertThat(statement.getTextContent())
                        .as("refund SQL %s 缺少 tenant_id 谓词", statement.getAttribute("id"))
                        .contains("tenant_id");
            }
        }
    }
}
