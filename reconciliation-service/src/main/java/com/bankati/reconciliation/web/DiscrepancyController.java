package com.bankati.reconciliation.web;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.reconciliation.domain.DiscrepancyKind;
import com.bankati.reconciliation.domain.DiscrepancyStatus;
import com.bankati.reconciliation.dto.DiscrepancyView;
import com.bankati.reconciliation.dto.PageView;
import com.bankati.reconciliation.dto.ResolveRequest;
import com.bankati.reconciliation.security.JwtVerifier;
import com.bankati.reconciliation.service.StaffQueryService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/reconciliation/discrepancies")
@SecurityRequirement(name = "bearerAuth")
public class DiscrepancyController {

    private final JwtVerifier jwt;
    private final StaffQueryService staff;

    public DiscrepancyController(JwtVerifier jwt, StaffQueryService staff) {
        this.jwt = jwt;
        this.staff = staff;
    }

    @GetMapping
    public PageView<DiscrepancyView> list(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) DiscrepancyStatus status,
            @RequestParam(required = false) DiscrepancyKind kind,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return staff.listDiscrepancies(jwt.authenticate(authorization), batchId, date, status, kind, page, size);
    }

    /** Clôture un écart avec une justification. Idempotent. */
    @PostMapping("/{id}/resolve")
    public DiscrepancyView resolve(@RequestHeader(value = "Authorization", required = false) String authorization,
                                   @PathVariable UUID id, @Valid @RequestBody ResolveRequest request) {
        return staff.resolve(jwt.authenticate(authorization), id, request.note());
    }
}
