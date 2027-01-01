package com.bankati.reconciliation.parse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ClearingCsvParserTest {

    private static final String HEADER = "transactionId,authorizationCode,type,amountCents,currency,cardMasked,merchantId,status,occurredAt";
    private final ClearingCsvParser parser = new ClearingCsvParser();
    private final String tx = UUID.randomUUID().toString();
    private final String merchant = UUID.randomUUID().toString();

    private byte[] file(String... lines) {
        return String.join("\n", lines).getBytes(StandardCharsets.UTF_8);
    }

    private String line(String card, String amount) {
        return tx + ",A1B2C3,CAPTURE," + amount + ",MAD," + card + "," + merchant + ",CAPTUREE,2026-12-14T09:30:17Z";
    }

    @Test
    void reads_a_valid_file_with_a_final_newline() {
        List<ClearingCsvParser.ParsedItem> items = parser.parse(file(HEADER, line("411111******1111", "12500"), ""));
        assertThat(items).singleElement().satisfies(i -> {
            assertThat(i.amountCents()).isEqualTo(12500);
            assertThat(i.cardMasked()).isEqualTo("411111******1111");
            assertThat(i.lineNo()).isEqualTo(2);
        });
    }

    @Test
    void accepts_a_byte_order_mark_and_windows_line_endings() {
        byte[] content = ("\uFEFF" + HEADER + "\r\n" + line("411111******1111", "100") + "\r\n").getBytes(StandardCharsets.UTF_8);
        assertThat(parser.parse(content)).hasSize(1);
    }

    @Test
    void a_full_card_number_is_refused_and_never_repeated_in_the_message() {
        assertThatThrownBy(() -> parser.parse(file(HEADER, line("4111111111111111", "100"))))
                .isInstanceOf(CsvFormatException.class)
                .hasMessageContaining("cardMasked")
                .hasMessageNotContaining("4111111111111111");
    }

    @Test
    void decimal_and_negative_amounts_are_refused() {
        assertThatThrownBy(() -> parser.parse(file(HEADER, line("411111******1111", "10.5")))).isInstanceOf(CsvFormatException.class);
        assertThatThrownBy(() -> parser.parse(file(HEADER, line("411111******1111", "-5")))).isInstanceOf(CsvFormatException.class);
        assertThatThrownBy(() -> parser.parse(file(HEADER, line("411111******1111", "0")))).isInstanceOf(CsvFormatException.class);
    }

    @Test
    void wrong_header_wrong_column_count_and_blank_line_in_the_middle_are_refused() {
        assertThatThrownBy(() -> parser.parse(file("a,b,c"))).isInstanceOf(CsvFormatException.class);
        assertThatThrownBy(() -> parser.parse(file(HEADER, "a,b,c"))).isInstanceOf(CsvFormatException.class);
        assertThatThrownBy(() -> parser.parse(file(HEADER, line("411111******1111", "1"), "", line("411111******1111", "1"))))
                .isInstanceOf(CsvFormatException.class);
    }

    @Test
    void dates_must_be_utc_and_status_must_match_the_type() {
        String local = tx + ",A1,CAPTURE,100,MAD,411111******1111," + merchant + ",CAPTUREE,2026-12-14T09:30:17+01:00";
        assertThatThrownBy(() -> parser.parse(file(HEADER, local))).isInstanceOf(CsvFormatException.class);
        String wrongStatus = tx + ",A1,REFUND,100,MAD,411111******1111," + merchant + ",CAPTUREE,2026-12-14T09:30:17Z";
        assertThatThrownBy(() -> parser.parse(file(HEADER, wrongStatus))).isInstanceOf(CsvFormatException.class);
    }

    @Test
    void invalid_utf8_is_refused() {
        assertThatThrownBy(() -> parser.parse(new byte[] {(byte) 0xC3, (byte) 0x28})).isInstanceOf(CsvFormatException.class);
    }

    @Test
    void an_empty_day_is_just_the_header() {
        assertThat(parser.parse(file(HEADER, ""))).isEmpty();
    }
}
