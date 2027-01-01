package com.bankati.issuer.web;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.config.DevTestCards;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.security.AuthenticatedUser;
import com.bankati.issuer.security.JwtVerifier;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Liste des cartes de test (numéros complets). N'existe qu'avec ISSUER_SEED_ENABLED=true ; agent ou admin seulement. */
@RestController
@RequestMapping("/api/issuer/dev")
@ConditionalOnProperty(prefix = "issuer.seed", name = "enabled", havingValue = "true")
@Tag(name = "Développement")
@SecurityRequirement(name = "bearerAuth")
public class DevController {

    private final DevTestCards registry;
    private final JwtVerifier jwt;

    public DevController(DevTestCards registry, JwtVerifier jwt) {
        this.registry = registry;
        this.jwt = jwt;
    }

    @GetMapping("/test-cards")
    public List<DevTestCards.Entry> testCards(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        AuthenticatedUser user = jwt.authenticate(authorization);
        if (!user.isStaff()) {
            throw Errors.forbidden();
        }
        return registry.all();
    }
}
