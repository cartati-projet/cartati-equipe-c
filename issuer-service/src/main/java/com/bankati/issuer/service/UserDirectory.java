package com.bankati.issuer.service;

import java.util.Optional;
import java.util.UUID;

import com.bankati.issuer.dto.UserInfo;

/** Annuaire des utilisateurs : le socle (user-service) reste seul maître de l'identité. */
public interface UserDirectory {

    /** Renvoie l'utilisateur, ou vide s'il n'existe pas. Lève 503 si le socle est injoignable. */
    Optional<UserInfo> find(UUID userId);
}
