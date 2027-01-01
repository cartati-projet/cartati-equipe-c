package com.bankati.issuer.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.DeclineCode;
import com.bankati.issuer.dto.CardCreatedResponse;
import com.bankati.issuer.support.IssuerIT;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Test de contrat : la réponse de l'issuer doit correspondre exactement à contrats/issuer-authorization.contract.json,
 * le fichier partagé par les trois équipes. Si un champ ou un code de refus change, ce test échoue.
 */
@AutoConfigureMockMvc
class ContractIT extends IssuerIT {

    private static final String INTERNAL = "jeton-interne-de-test-uniquement";
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private MockMvc mvc;

    private static JsonNode contract() throws Exception {
        // Maven exécute les tests depuis le dossier du module ; le contrat est à la racine du dépôt.
        Path path = Path.of("..", "contrats", "issuer-authorization.contract.json");
        if (!Files.exists(path)) {
            path = Path.of("contrats", "issuer-authorization.contract.json");
        }
        return JSON.readTree(Files.readString(path));
    }

    private static List<String> texts(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.asText()));
        return out;
    }

    private JsonNode authorize(CardCreatedResponse c, String amount) throws Exception {
        UUID tx = UUID.randomUUID();
        String body = """
                {"transactionId":"%s","merchantId":"%s","merchantCountry":"MA","amountCents":%s,"currency":"MAD",
                 "channel":"TERMINAL","requestedAt":"2026-12-22T10:00:00Z",
                 "card":{"number":"%s","expiryMonth":%d,"expiryYear":%d,"cvv":"%s"}}
                """.formatted(tx, MERCHANT, amount, c.number(), c.card().expiryMonth(), c.card().expiryYear(), c.cvv());
        String response = mvc.perform(post("/internal/authorizations").header("X-Internal-Token", INTERNAL)
                        .header("X-Transaction-Id", tx.toString()).header("Idempotency-Key", tx.toString())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JSON.readTree(response);
    }

    @Test
    void enumerations_match_the_shared_contract() throws Exception {
        JsonNode contract = contract();
        assertThat(texts(contract.get("statuses"))).containsExactlyInAnyOrder(
                java.util.Arrays.stream(AuthStatus.values()).map(Enum::name).toArray(String[]::new));
        assertThat(texts(contract.get("declineCodes"))).containsExactlyInAnyOrder(
                java.util.Arrays.stream(DeclineCode.values()).map(Enum::name).toArray(String[]::new));
    }

    @Test
    void approved_and_refused_responses_have_exactly_the_contract_fields() throws Exception {
        List<String> expected = texts(contract().get("responseFields"));
        Fixture f = fixture(100_00);

        JsonNode approved = authorize(f.card(), "1000");
        assertThat(approved.get("status").asText()).isEqualTo("AUTORISEE");
        assertThat(texts(fieldNames(approved))).containsExactlyInAnyOrderElementsOf(expected);

        JsonNode refused = authorize(f.card(), "9999999");
        assertThat(refused.get("status").asText()).isEqualTo("REFUSEE");
        assertThat(refused.get("declineCode").asText()).isEqualTo("SOLDE_INSUFFISANT");
        assertThat(texts(fieldNames(refused))).containsExactlyInAnyOrderElementsOf(expected);
    }

    private static JsonNode fieldNames(JsonNode node) {
        var array = JSON.createArrayNode();
        node.fieldNames().forEachRemaining(array::add);
        return array;
    }
}
