package com.bankati.issuer.dto;

import java.util.UUID;

import com.bankati.issuer.domain.Role;

/** Vue minimale d'un utilisateur du socle (contrat issuer-user.openapi.yaml). */
public record UserInfo(UUID id, Role role, String status, String firstName, String lastName) {

    public boolean isActive() {
        return "ACTIVE".equals(status);
    }
}
