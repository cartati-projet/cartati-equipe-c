package com.bankati.issuer.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record OtpRequest(@NotNull @Pattern(regexp = "^[0-9]{6}$") String otp) {

    @Override
    public String toString() {
        return "OtpRequest[otp=***]";
    }
}
