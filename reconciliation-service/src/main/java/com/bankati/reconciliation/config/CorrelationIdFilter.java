package com.bankati.reconciliation.config;

import java.io.IOException;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Place l'identifiant de corrélation du socle et l'identifiant de transaction (X-Transaction-Id) dans le MDC :
 * chaque ligne de log d'une requête les affiche, ce qui permet de suivre un paiement de bout en bout.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Correlation-Id";
    public static final String TRANSACTION_HEADER = "X-Transaction-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String received = request.getHeader(HEADER);
        String correlationId = (received == null || received.isBlank()) ? UUID.randomUUID().toString() : received;
        MDC.put("correlationId", correlationId);
        String transactionId = request.getHeader(TRANSACTION_HEADER);
        if (transactionId != null && !transactionId.isBlank()) {
            MDC.put("transactionId", transactionId);
        }
        response.setHeader(HEADER, correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove("correlationId");
            MDC.remove("transactionId");
        }
    }
}
