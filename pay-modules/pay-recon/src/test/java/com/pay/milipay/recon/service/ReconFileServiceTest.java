package com.pay.milipay.recon.service;

import com.pay.milipay.recon.*;
import com.pay.milipay.recon.service.*;
import com.pay.milipay.recon.repository.*;
import com.pay.milipay.recon.repository.model.*;

import com.pay.milipay.recon.service.impl.ReconFileServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.recon.repository.model.ReconFilePO;
import com.pay.milipay.recon.repository.ReconFileRepository;
import com.pay.milipay.recon.service.ReconFileService;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReconFileServiceTest {

    @Mock private ReconFileRepository mapper;

    @Test
    void parses_valid_csv() {
        when(mapper.selectOne(any())).thenReturn(null);
        ReconFileService.ParseResult result = new ReconFileServiceImpl(mapper)
                .registerAndParse("WXPAY", LocalDate.of(2026, 12, 4), "bill.csv",
                        "P1,100,1,SUCCESS\nP2,200,2,SUCCESS");
        assertThat(result.file().status).isEqualTo("PARSED");
        assertThat(result.lines()).hasSize(2);
        assertThat(result.file().fileAmount).isEqualTo(300);
    }

    @Test
    void duplicate_file_hash_is_not_reparsed() {
        ReconFilePO existing = new ReconFilePO();
        existing.status = "PARSED";
        when(mapper.selectOne(any())).thenReturn(existing);

        ReconFileService.ParseResult result = new ReconFileServiceImpl(mapper)
                .registerAndParse("WXPAY", LocalDate.of(2026, 12, 4), "bill.csv", "P1,100,1,SUCCESS");

        assertThat(result.lines()).isEmpty();
    }

    @Test
    void pull_from_url_parses_file() throws Exception {
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer
                .create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/bill", exchange -> {
            byte[] bytes = "P1,100,1,SUCCESS".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            when(mapper.selectOne(any())).thenReturn(null);
            ReconFileService.ParseResult result = new ReconFileServiceImpl(mapper).pullAndParse(
                    "WXPAY", LocalDate.of(2026, 12, 4),
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/bill", "bill.csv");
            assertThat(result.lines()).hasSize(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void channel_rows_are_backfilled_with_tenant_and_merchant() {
        when(mapper.selectOne(any())).thenReturn(null);
        com.pay.milipay.contracts.trade.TradeQueryApi trade =
                org.mockito.Mockito.mock(com.pay.milipay.contracts.trade.TradeQueryApi.class);
        when(trade.findByPayNo("P1")).thenReturn(java.util.Optional.of(
                new com.pay.milipay.contracts.trade.TradeQueryApi.PaySnapshot(
                        "P1", "T1", "M1", "WXPAY", 100, 100, "SUCCESS")));
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.trade.TradeQueryApi>
                provider = org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(trade);

        ReconFileService.ParseResult result = new ReconFileServiceImpl(mapper, provider)
                .registerAndParse("WXPAY", LocalDate.of(2026, 12, 4), "bill.csv",
                        "P1,100,1,SUCCESS");

        assertThat(result.lines().get(0).tenantId()).isEqualTo("T1");
        assertThat(result.lines().get(0).mchNo()).isEqualTo("M1");
    }

    @Test
    void file_supplied_tenant_and_merchant_columns_take_precedence() {
        when(mapper.selectOne(any())).thenReturn(null);

        ReconFileService.ParseResult result = new ReconFileServiceImpl(mapper)
                .registerAndParse("WXPAY", LocalDate.of(2026, 12, 4), "bill.csv",
                        "P1,100,1,SUCCESS,T9,M9");

        assertThat(result.lines().get(0).tenantId()).isEqualTo("T9");
        assertThat(result.lines().get(0).mchNo()).isEqualTo("M9");
    }

    @Test
    void malformed_row_marks_file_failed() {
        when(mapper.selectOne(any())).thenReturn(null);

        ReconFileService.ParseResult result = new ReconFileServiceImpl(mapper)
                .registerAndParse("WXPAY", LocalDate.of(2026, 12, 4), "bill.csv", "bad-row");

        assertThat(result.file().status).isEqualTo("FAILED");
        assertThat(result.lines()).isEmpty();
    }
}
