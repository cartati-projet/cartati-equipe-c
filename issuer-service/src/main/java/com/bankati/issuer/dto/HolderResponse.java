package com.bankati.issuer.dto;

import java.util.UUID;

import com.bankati.issuer.domain.Holder;

public record HolderResponse(UUID id, UUID userId, String fullName) {

    public static HolderResponse from(Holder h) {
        return new HolderResponse(h.getId(), h.getUserId(), h.getFullName());
    }
}
