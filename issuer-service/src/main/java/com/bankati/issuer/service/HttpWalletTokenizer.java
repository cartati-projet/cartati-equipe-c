package com.bankati.issuer.service;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bankati.issuer.config.InternalTokenFilter;
import com.bankati.issuer.config.IssuerProperties;
import com.bankati.issuer.exception.Errors;

/** Appelle POST /internal/wallet-tokens et DELETE /internal/wallet-tokens (contrat switch-internal.openapi.yaml). */
@Component
public class HttpWalletTokenizer implements WalletTokenizer {

    private static final Logger log = LoggerFactory.getLogger(HttpWalletTokenizer.class);

    private record Created(String token) {
    }

    private final RestClient client;
    private final String internalToken;

    public HttpWalletTokenizer(RestClient.Builder builder, IssuerProperties properties) {
        this.client = builder.baseUrl(properties.switchServiceUrl()).build();
        this.internalToken = properties.internalToken();
    }

    @Override
    public String enroll(UUID cardId, String pan, int expiryMonth, int expiryYear) {
        try {
            // Le numéro part dans le corps de la requête, jamais dans l'URL, et n'est jamais journalisé.
            Created created = client.post()
                    .uri("/internal/wallet-tokens")
                    .header(InternalTokenFilter.HEADER, internalToken)
                    .body(Map.of("cardRef", cardId, "number", pan, "expiryMonth", expiryMonth, "expiryYear", expiryYear))
                    .retrieve()
                    .body(Created.class);
            if (created == null || created.token() == null || created.token().isBlank()) {
                throw Errors.serviceUnavailable("Le service de jetons a répondu sans jeton");
            }
            return created.token();
        } catch (RestClientException e) {
            log.warn("switch-service injoignable ou en erreur (jeton portefeuille) : {}", e.getClass().getSimpleName());
            throw Errors.serviceUnavailable("Le service de jetons est indisponible, réessayez");
        }
    }

    @Override
    public void revoke(UUID cardId) {
        try {
            client.delete()
                    .uri("/internal/wallet-tokens/{cardRef}", cardId)
                    .header(InternalTokenFilter.HEADER, internalToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            // La carte n'est de toute façon plus acceptée en WALLET (l'émetteur l'a retirée du portefeuille).
            log.warn("Révocation du jeton portefeuille non confirmée par le switch : {}", e.getClass().getSimpleName());
        }
    }
}
