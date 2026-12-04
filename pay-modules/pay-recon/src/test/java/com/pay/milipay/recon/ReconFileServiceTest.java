package com.pay.milipay.recon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pay.milipay.recon.entity.ReconFilePO;
import com.pay.milipay.recon.mapper.ReconFileMapper;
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

    @Mock private ReconFileMapper mapper;

    @Test
    void parses_valid_csv() {
        when(mapper.selectOne(any())).thenReturn(null);
        ReconFileService.ParseResult result = new ReconFileService(mapper)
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

        ReconFileService.ParseResult result = new ReconFileService(mapper)
                .registerAndParse("WXPAY", LocalDate.of(2026, 12, 4), "bill.csv", "P1,100,1,SUCCESS");

        assertThat(result.lines()).isEmpty();
    }

    @Test
    void malformed_row_marks_file_failed() {
        when(mapper.selectOne(any())).thenReturn(null);

        ReconFileService.ParseResult result = new ReconFileService(mapper)
                .registerAndParse("WXPAY", LocalDate.of(2026, 12, 4), "bill.csv", "bad-row");

        assertThat(result.file().status).isEqualTo("FAILED");
        assertThat(result.lines()).isEmpty();
    }
}
