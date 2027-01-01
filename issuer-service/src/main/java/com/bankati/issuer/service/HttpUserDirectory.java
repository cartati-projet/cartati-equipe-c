package com.bankati.issuer.service;

import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bankati.issuer.config.InternalTokenFilter;
import com.bankati.issuer.config.IssuerProperties;
import com.bankati.issuer.dto.UserInfo;
import com.bankati.issuer.exception.Errors;

/** Appelle GET /internal/users/{userId} sur user-service (contrat issuer-user.openapi.yaml). */
@Component
public class HttpUserDirectory implements UserDirectory {

    private static final Logger log = LoggerFactory.getLogger(HttpUserDirectory.class);

    private final RestClient client;
    private final String internalToken;

    public HttpUserDirectory(RestClient.Builder builder, IssuerProperties properties) {
        this.client = builder.baseUrl(properties.userServiceUrl()).build();
        this.internalToken = properties.internalToken();
    }

    @Override
    public Optional<UserInfo> find(UUID userId) {
        try {
            UserInfo info = client.get()
                    .uri("/internal/users/{id}", userId)
                    .header(InternalTokenFilter.HEADER, internalToken)
                    .retrieve()
                    .body(UserInfo.class);
            return Optional.ofNullable(info);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            log.warn("user-service injoignable ou en erreur : {}", e.getClass().getSimpleName());
            throw Errors.serviceUnavailable("Le service des utilisateurs est indisponible");
        }
    }
}
