package com.bankati.reconciliation.client;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bankati.reconciliation.config.InternalTokenFilter;
import com.bankati.reconciliation.config.ReconciliationProperties;
import com.bankati.reconciliation.domain.ItemType;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Appelle GET /internal/ledger?date&page&size sur issuer-service, page après page. Délai du contrat : 30 s. */
@Component
public class HttpIssuerLedgerClient implements IssuerLedgerClient {

    private static final Logger log = LoggerFactory.getLogger(HttpIssuerLedgerClient.class);

    private final RestClient client;
    private final String internalToken;
    private final int pageSize;
    private final int maxPages;

    public HttpIssuerLedgerClient(RestClient.Builder builder, ReconciliationProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) properties.issuer().connectTimeout().toMillis());
        factory.setReadTimeout((int) properties.issuer().readTimeout().toMillis());
        this.client = builder.baseUrl(properties.issuerServiceUrl()).requestFactory(factory).build();
        this.internalToken = properties.internalToken();
        this.pageSize = properties.issuer().pageSize();
        this.maxPages = properties.issuer().maxPages();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Page(LocalDate businessDate, int page, int size, long totalItems, long captureTotalCents,
                long refundTotalCents, List<Row> items) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Row(UUID transactionId, String authorizationCode, ItemType type, long amountCents, String currency,
               String cardMasked, UUID merchantId, String status, java.time.Instant occurredAt) {
    }

    @Override
    public IssuerLedger fetchDay(LocalDate businessDate) {
        List<IssuerLedger.Item> all = new ArrayList<>();
        long total = -1;
        long captureTotal = 0;
        long refundTotal = 0;
        for (int page = 0; page < maxPages; page++) {
            Page body = fetchPage(businessDate, page);
            if (body == null || body.items() == null) {
                throw new IssuerUnavailableException("Réponse vide de l'émetteur");
            }
            if (page == 0) {
                total = body.totalItems();
                captureTotal = body.captureTotalCents();
                refundTotal = body.refundTotalCents();
            } else if (body.totalItems() != total) {
                // Le journal a changé pendant la lecture : mieux vaut recommencer que comparer un état bancal.
                throw new IssuerUnavailableException("Le journal de l'émetteur a changé pendant la lecture");
            }
            for (Row r : body.items()) {
                all.add(new IssuerLedger.Item(r.transactionId(), r.authorizationCode(), r.type(), r.amountCents(),
                        r.currency(), r.cardMasked(), r.merchantId(), r.status(), r.occurredAt()));
            }
            if (all.size() >= total || body.items().isEmpty()) {
                break;
            }
        }
        if (all.size() != total) {
            throw new IssuerUnavailableException("Journal de l'émetteur incomplet : " + all.size() + " lignes sur " + total);
        }
        return new IssuerLedger(businessDate, captureTotal, refundTotal, List.copyOf(all));
    }

    private Page fetchPage(LocalDate date, int page) {
        try {
            return client.get()
                    .uri(uri -> uri.path("/internal/ledger").queryParam("date", date).queryParam("page", page)
                            .queryParam("size", pageSize).build())
                    .header(InternalTokenFilter.HEADER, internalToken)
                    .retrieve()
                    .body(Page.class);
        } catch (RestClientException e) {
            // Seule la classe d'erreur est journalisée : jamais le corps de la réponse.
            log.warn("Journal de l'émetteur indisponible (page {}) : {}", page, e.getClass().getSimpleName());
            throw new IssuerUnavailableException("Journal de l'émetteur indisponible : " + e.getClass().getSimpleName());
        }
    }
}
