package com.bankati.reconciliation.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Protège tout /internal/** : l'appelant doit envoyer l'en-tête X-Internal-Token égal au secret partagé.
 * Si le secret n'est pas configuré, on refuse tout (échec fermé) plutôt que de laisser les appels ouverts.
 * Le gateway ne route jamais /internal : cette protection vient en plus, pas à la place.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class InternalTokenFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Internal-Token";

    private final byte[] expected;

    public InternalTokenFilter(ReconciliationProperties properties) {
        String token = properties.internalToken();
        this.expected = (token == null || token.isBlank()) ? null : token.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String received = request.getHeader(HEADER);
        boolean ok = expected != null && received != null
                // Comparaison en temps constant : pas de fuite d'information par le temps de réponse.
                && MessageDigest.isEqual(expected, received.getBytes(StandardCharsets.UTF_8));
        if (!ok) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"UNAUTHORIZED_INTERNAL\","
                    + "\"status\":401,\"detail\":\"Jeton interne absent ou invalide\",\"code\":\"UNAUTHORIZED_INTERNAL\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
