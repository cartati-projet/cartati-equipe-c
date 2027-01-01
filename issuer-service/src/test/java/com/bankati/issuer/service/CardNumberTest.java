package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;


import org.junit.jupiter.api.Test;


class CardNumberTest {

    @Test
    void luhn_accepts_known_valid_numbers_and_rejects_altered_ones() {
        assertThat(Luhn.isValid("4111111111111111")).isTrue();
        assertThat(Luhn.isValid("4111111111111112")).isFalse();
        assertThat(Luhn.isValid("4000000000000002")).isTrue();
    }

    @Test
    void check_digit_completes_a_15_digit_body() {
        String body = "400000000000001";
        assertThat(Luhn.isValid(body + Luhn.checkDigit(body))).isTrue();
    }
}
