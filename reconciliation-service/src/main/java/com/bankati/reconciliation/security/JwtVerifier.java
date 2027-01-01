package com.bankati.reconciliation.security;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.bankati.reconciliation.domain.Role;
import com.bankati.reconciliation.exception.Errors;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Vérifie les JWT émis par user-service (même clé JWT_SECRET). Le gateway les a déjà vérifiés,
 * mais on revérifie ici : un appel direct au service ne contourne pas l'authentification.
 *
 * Limite connue : le rôle est lu dans le jeton (valable 30 minutes par défaut). Un utilisateur bloqué
 * dans le socle garde donc son accès jusqu'à l'expiration de son jeton.
 */
@Component
public class JwtVerifier {

    private static final String BEARER = "Bearer ";

    private final JwtParser parser;

    public JwtVerifier(@Value("${bankati.jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET doit contenir au moins 32 caractères");
        }
        SecretKey key = Keys.hmacShaKeyFor(bytes);
        this.parser = Jwts.parser().verifyWith(key).build();
    }

    public AuthenticatedUser authenticate(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER)) {
            throw Errors.unauthenticated();
        }
        String token = authorizationHeader.substring(BEARER.length()).trim();
        try {
            Claims claims = parser.parseSignedClaims(token).getPayload();
            UUID userId = UUID.fromString(claims.getSubject());
            Role role = Role.valueOf(claims.get("role", String.class));
            return new AuthenticatedUser(userId, role);
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            throw Errors.unauthenticated();
        }
    }
}
