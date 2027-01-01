package com.bankati.reconciliation.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import com.bankati.reconciliation.domain.ItemType;
import com.bankati.reconciliation.support.ClearingFixtures;
import com.bankati.reconciliation.support.ClearingFixtures.Row;
import com.bankati.reconciliation.support.ReconciliationIT;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** Contrat HTTP : jeton interne, multipart, codes de réponse, accès réservé aux agents, rien de sensible exposé. */
@AutoConfigureMockMvc
class ApiIT extends ReconciliationIT {

    private static final String JWT_SECRET = "cle-de-test-uniquement-minimum-32-caracteres-0123456789";
    private static final String INTERNAL = "jeton-interne-de-test-uniquement";

    @Autowired
    private MockMvc mvc;

    private String jwt(String role) {
        return "Bearer " + Jwts.builder().subject(UUID.randomUUID().toString()).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 600_000))
                .signWith(Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private MockHttpServletRequestBuilder upload(String metadata, byte[] file, boolean withToken) {
        MockMultipartHttpServletRequestBuilder b = multipart("/internal/clearing-files")
                .file(new MockMultipartFile("metadata", "", "application/json", metadata.getBytes(StandardCharsets.UTF_8)))
                .file(new MockMultipartFile("file", "clearing.csv", "text/csv", file));
        return withToken ? b.header("X-Internal-Token", INTERNAL) : b;
    }

    @Test
    void internal_endpoints_require_the_internal_token() throws Exception {
        Row a = Row.capture(100);
        byte[] file = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a)));
        String meta = ClearingFixtures.metadata(UUID.randomUUID(), day, List.of(a), file);
        mvc.perform(upload(meta, file, false)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED_INTERNAL"));
        mvc.perform(get("/internal/clearing-files/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    @Test
    void new_file_is_202_replay_is_200_conflict_is_409() throws Exception {
        Row a = Row.capture(12_500);
        issuerHas(a);
        byte[] file = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a)));
        UUID batchId = UUID.randomUUID();
        String meta = ClearingFixtures.metadata(batchId, day, List.of(a), file);

        mvc.perform(upload(meta, file, true)).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.batchId").value(batchId.toString()));
        mvc.perform(upload(meta, file, true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECONCILED"));

        Row b = Row.capture(1);
        byte[] other = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a, b)));
        mvc.perform(upload(ClearingFixtures.metadata(batchId, day, List.of(a, b), other), other, true))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BATCH_CONFLICT"));

        mvc.perform(get("/internal/clearing-files/" + batchId).header("X-Internal-Token", INTERNAL))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECONCILED"));
    }

    @Test
    void bad_checksum_unknown_batch_and_leaked_card_number_are_refused_cleanly() throws Exception {
        Row a = Row.capture(100);
        byte[] file = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(a)));
        String meta = ClearingFixtures.metadata(UUID.randomUUID(), day, List.of(a), file)
                .replaceAll("\"sha256\":\"[a-f0-9]{64}\"", "\"sha256\":\"" + "0".repeat(64) + "\"");
        mvc.perform(upload(meta, file, true)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHECKSUM_MISMATCH"));

        mvc.perform(get("/internal/clearing-files/" + UUID.randomUUID()).header("X-Internal-Token", INTERNAL))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("BATCH_NOT_FOUND"));

        Row leaked = new Row(UUID.randomUUID(), ItemType.CAPTURE, 100, "MAD", "4111111111111111",
                ClearingFixtures.MERCHANT, "AUTH1");
        byte[] bad = ClearingFixtures.bytes(ClearingFixtures.csv(List.of(leaked)));
        mvc.perform(upload(ClearingFixtures.metadata(UUID.randomUUID(), day, List.of(leaked), bad), bad, true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("4111111111111111"))));
    }

    @Test
    void missing_file_part_is_a_validation_error() throws Exception {
        mvc.perform(multipart("/internal/clearing-files")
                        .file(new MockMultipartFile("metadata", "", "application/json",
                                "{}".getBytes(StandardCharsets.UTF_8)))
                        .header("X-Internal-Token", INTERNAL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void staff_can_follow_batches_and_close_a_discrepancy_but_clients_cannot() throws Exception {
        Row onlySwitch = Row.capture(7_000);
        UUID batchId = send(List.of(onlySwitch));
        UUID discrepancyId = discrepancies.findByBatchId(batchId).get(0).getId();
        String batchUrl = "/api/reconciliation/batches/" + batchId;

        mvc.perform(get(batchUrl)).andExpect(status().isUnauthorized());
        mvc.perform(get(batchUrl).header("Authorization", "Bearer abc.def.ghi")).andExpect(status().isUnauthorized());
        mvc.perform(get(batchUrl).header("Authorization", jwt("CLIENT"))).andExpect(status().isForbidden());

        mvc.perform(get(batchUrl).header("Authorization", jwt("AGENT"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECONCILED"))
                .andExpect(jsonPath("$.openDiscrepancies").value(1));
        mvc.perform(get("/api/reconciliation/discrepancies").param("batchId", batchId.toString())
                        .param("status", "OPEN").header("Authorization", jwt("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].kind").value("MISSING_AT_ISSUER"));
        mvc.perform(get(batchUrl + "/runs").header("Authorization", jwt("AGENT"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].captureDifferenceCents").value(-7_000));

        String resolveUrl = "/api/reconciliation/discrepancies/" + discrepancyId + "/resolve";
        mvc.perform(post(resolveUrl).header("Authorization", jwt("CLIENT")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"ok\"}")).andExpect(status().isForbidden());
        mvc.perform(post(resolveUrl).header("Authorization", jwt("AGENT")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"\"}")).andExpect(status().isBadRequest());
        mvc.perform(post(resolveUrl).header("Authorization", jwt("AGENT")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Régularisé avec la banque acquéreuse\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));
        mvc.perform(get(batchUrl).header("Authorization", jwt("AGENT")))
                .andExpect(jsonPath("$.openDiscrepancies").value(0));
    }

    @Test
    void unknown_batch_for_staff_is_a_404() throws Exception {
        mvc.perform(get("/api/reconciliation/batches/" + UUID.randomUUID()).header("Authorization", jwt("AGENT")))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("BATCH_NOT_FOUND"));
    }
}
