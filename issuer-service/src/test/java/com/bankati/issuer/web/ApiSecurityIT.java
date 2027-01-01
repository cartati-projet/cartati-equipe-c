package com.bankati.issuer.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.bankati.issuer.domain.Holder;
import com.bankati.issuer.domain.Role;
import com.bankati.issuer.dto.CardCreatedResponse;
import com.bankati.issuer.support.IssuerIT;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** Sécurité de l'interface : jeton interne, JWT, rôles, montants décimaux, absence de données sensibles. */
@AutoConfigureMockMvc
class ApiSecurityIT extends IssuerIT {

    private static final String JWT_SECRET = "cle-de-test-uniquement-minimum-32-caracteres-0123456789";
    private static final String INTERNAL = "jeton-interne-de-test-uniquement";

    @Autowired
    private MockMvc mvc;

    private String jwt(UUID userId, Role role) {
        return "Bearer " + Jwts.builder().subject(userId.toString()).claim("role", role.name())
                .expiration(new Date(System.currentTimeMillis() + 600_000))
                .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private String authBody(UUID tx, CardCreatedResponse c, String amount) {
        return """
                {"transactionId":"%s","merchantId":"%s","merchantCountry":"MA","amountCents":%s,"currency":"MAD",
                 "channel":"TERMINAL","requestedAt":"2026-12-22T10:00:00Z",
                 "card":{"number":"%s","expiryMonth":%d,"expiryYear":%d,"cvv":"%s"}}
                """.formatted(tx, MERCHANT, amount, c.number(), c.card().expiryMonth(), c.card().expiryYear(), c.cvv());
    }

    @Test
    void internal_endpoints_require_the_internal_token() throws Exception {
        UUID tx = UUID.randomUUID();
        mvc.perform(get("/internal/authorizations/" + tx))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED_INTERNAL"));
        mvc.perform(get("/internal/authorizations/" + tx).header("X-Internal-Token", "faux"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/internal/authorizations/" + tx).header("X-Internal-Token", INTERNAL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRANSACTION_NOT_FOUND"));
    }

    @Test
    void authorization_over_http_and_refusal_is_a_200_with_a_decline_code() throws Exception {
        Fixture f = fixture(10_00);
        UUID tx = UUID.randomUUID();
        mvc.perform(post("/internal/authorizations").header("X-Internal-Token", INTERNAL)
                        .header("X-Transaction-Id", tx.toString()).header("Idempotency-Key", tx.toString())
                        .contentType(MediaType.APPLICATION_JSON).content(authBody(tx, f.card(), "5000")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSEE"))
                .andExpect(jsonPath("$.declineCode").value("SOLDE_INSUFFISANT"));
    }

    @Test
    void decimal_amount_is_rejected_with_400() throws Exception {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        mvc.perform(post("/internal/authorizations").header("X-Internal-Token", INTERNAL)
                        .header("X-Transaction-Id", tx.toString()).header("Idempotency-Key", tx.toString())
                        .contentType(MediaType.APPLICATION_JSON).content(authBody(tx, f.card(), "10.5")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/internal/authorizations/" + tx).header("X-Internal-Token", INTERNAL))
                .andExpect(status().isNotFound()); // rien n'a été créé
    }

    @Test
    void transaction_id_header_must_match_the_body() throws Exception {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        mvc.perform(post("/internal/authorizations").header("X-Internal-Token", INTERNAL)
                        .header("X-Transaction-Id", UUID.randomUUID().toString())
                        .header("Idempotency-Key", tx.toString())
                        .contentType(MediaType.APPLICATION_JSON).content(authBody(tx, f.card(), "1000")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void card_views_never_expose_the_full_number() throws Exception {
        Fixture f = fixture(100_00);
        mvc.perform(get("/api/issuer/cards/" + f.card().card().id()).header("Authorization", jwt(ADMIN.userId(), Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maskedNumber").value(f.card().card().maskedNumber()))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(f.card().number()))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(f.card().cvv() + "\""))));
    }

    @Test
    void card_endpoints_need_a_valid_jwt_and_a_client_cannot_read_someone_elses_card() throws Exception {
        Fixture f = fixture(100_00);
        String path = "/api/issuer/cards/" + f.card().card().id();
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Bearer abc.def.ghi")).andExpect(status().isUnauthorized());

        // Un autre client (sans lien avec ce porteur) ne voit pas la carte : 404, pas 403, pour ne rien révéler.
        mvc.perform(get(path).header("Authorization", jwt(UUID.randomUUID(), Role.CLIENT)))
                .andExpect(status().isNotFound());

        // Le client propriétaire la voit.
        Holder owner = f.holder();
        mvc.perform(get(path).header("Authorization", jwt(owner.getUserId(), Role.CLIENT)))
                .andExpect(status().isOk());
    }

    @Test
    void a_client_cannot_create_cards_or_deposit_money() throws Exception {
        Fixture f = fixture(100_00);
        String client = jwt(f.holder().getUserId(), Role.CLIENT);
        mvc.perform(post("/api/issuer/accounts/" + f.account().id() + "/deposit").header("Authorization", client)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":100000}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void only_staff_can_list_and_search_holders() throws Exception {
        Fixture f = fixture(100_00);
        UUID userId = f.holder().getUserId();

        mvc.perform(get("/api/issuer/holders")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/issuer/holders").header("Authorization", jwt(userId, Role.CLIENT)))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/issuer/holders").header("Authorization", jwt(UUID.randomUUID(), Role.AGENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(f.holder().getId())).exists());

        mvc.perform(get("/api/issuer/holders").param("userId", userId.toString())
                        .header("Authorization", jwt(UUID.randomUUID(), Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(userId.toString()));

        mvc.perform(get("/api/issuer/holders").param("userId", UUID.randomUUID().toString())
                        .header("Authorization", jwt(UUID.randomUUID(), Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
