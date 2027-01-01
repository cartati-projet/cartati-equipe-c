package com.bankati.issuer.web;

import java.time.Clock;
import java.util.List;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.domain.Holder;
import com.bankati.issuer.dto.OtpMessageView;
import com.bankati.issuer.security.AuthenticatedUser;
import com.bankati.issuer.security.JwtVerifier;
import com.bankati.issuer.service.AccessService;
import com.bankati.issuer.service.OtpOutbox;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/issuer/me")
@Tag(name = "Espace porteur")
@SecurityRequirement(name = "bearerAuth")
public class MeController {

    private final OtpOutbox outbox;
    private final AccessService access;
    private final JwtVerifier jwt;
    private final Clock clock;

    public MeController(OtpOutbox outbox, AccessService access, JwtVerifier jwt, Clock clock) {
        this.outbox = outbox;
        this.access = access;
        this.jwt = jwt;
        this.clock = clock;
    }

    /**
     * Codes de confirmation en attente pour le porteur connecté : simule le SMS reçu pour un paiement en ligne.
     * Les codes sont affichés dans l'application du porteur, jamais écrits dans les logs.
     */
    @GetMapping("/otp-messages")
    @Transactional(readOnly = true)
    public List<OtpMessageView> otpMessages(@RequestHeader(value = "Authorization", required = false) String authorization) {
        AuthenticatedUser user = jwt.authenticate(authorization);
        Holder holder = access.holderOfUser(user);
        return outbox.pendingFor(holder.getId(), clock.instant()).stream().map(OtpMessageView::from).toList();
    }
}
