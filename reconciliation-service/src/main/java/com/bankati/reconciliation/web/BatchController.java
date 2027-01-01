package com.bankati.reconciliation.web;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.reconciliation.dto.BatchView;
import com.bankati.reconciliation.dto.PageView;
import com.bankati.reconciliation.dto.RunView;
import com.bankati.reconciliation.exception.Errors;
import com.bankati.reconciliation.security.AuthenticatedUser;
import com.bankati.reconciliation.security.JwtVerifier;
import com.bankati.reconciliation.service.ReconciliationService;
import com.bankati.reconciliation.service.StaffQueryService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;

/** Suivi des lots pour les agents et administrateurs (via la gateway, avec un JWT). */
@RestController
@RequestMapping("/api/reconciliation/batches")
@SecurityRequirement(name = "bearerAuth")
public class BatchController {

    private final JwtVerifier jwt;
    private final StaffQueryService staff;
    private final ReconciliationService reconciliation;

    public BatchController(JwtVerifier jwt, StaffQueryService staff, ReconciliationService reconciliation) {
        this.jwt = jwt;
        this.staff = staff;
        this.reconciliation = reconciliation;
    }

    @GetMapping
    public PageView<BatchView> list(@RequestHeader(value = "Authorization", required = false) String authorization,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return staff.listBatches(jwt.authenticate(authorization), page, size);
    }

    @GetMapping("/{batchId}")
    public BatchView get(@RequestHeader(value = "Authorization", required = false) String authorization,
                         @PathVariable UUID batchId) {
        return staff.getBatch(jwt.authenticate(authorization), batchId);
    }

    @GetMapping("/{batchId}/runs")
    public List<RunView> runs(@RequestHeader(value = "Authorization", required = false) String authorization,
                              @PathVariable UUID batchId) {
        return staff.runsOf(jwt.authenticate(authorization), batchId);
    }

    /**
     * Relance la comparaison, exécutée tout de suite (par exemple après la correction d'un écart côté émetteur). Les écarts déjà clos ne
     * sont pas rouverts ; ceux qui ont disparu passent en AUTO_CLEARED.
     */
    @PostMapping("/{batchId}/reconcile")
    public BatchView reconcile(@RequestHeader(value = "Authorization", required = false) String authorization,
                               @PathVariable UUID batchId) {
        AuthenticatedUser user = jwt.authenticate(authorization);
        StaffQueryService.requireStaff(user);
        staff.getBatch(user, batchId); // 404 BATCH_NOT_FOUND si inconnu
        if (!reconciliation.reconcile(batchId, true)) {
            throw Errors.invalidTransition("Une comparaison de ce lot est déjà en cours");
        }
        return staff.getBatch(user, batchId);
    }
}
