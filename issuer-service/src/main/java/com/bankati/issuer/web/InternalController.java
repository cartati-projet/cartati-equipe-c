package com.bankati.issuer.web;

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

import com.bankati.issuer.dto.AuthorizationRequest;
import com.bankati.issuer.dto.AuthorizationResponse;
import com.bankati.issuer.dto.CancellationRequest;
import com.bankati.issuer.dto.CaptureRequest;
import com.bankati.issuer.dto.LedgerPageResponse;
import com.bankati.issuer.dto.OtpRequest;
import com.bankati.issuer.dto.RefundRequest;
import com.bankati.issuer.dto.RefundResponse;
import com.bankati.issuer.dto.TransactionStatusResponse;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.service.AuthorizationService;
import com.bankati.issuer.service.LedgerService;
import com.bankati.issuer.service.PaymentOperationsService;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Appels de service à service : switch vers émetteur (contrat switch-issuer.openapi.yaml) et réconciliation
 * vers émetteur (contrat reconciliation-issuer.openapi.yaml). Jamais routés par le gateway ;
 * le filtre InternalTokenFilter exige l'en-tête X-Internal-Token.
 */
@RestController
@RequestMapping("/internal")
@Tag(name = "Interne : switch et réconciliation")
public class InternalController {

    private final AuthorizationService authorizations;
    private final PaymentOperationsService operations;
    private final LedgerService ledger;

    public InternalController(AuthorizationService authorizations, PaymentOperationsService operations,
                              LedgerService ledger) {
        this.authorizations = authorizations;
        this.operations = operations;
        this.ledger = ledger;
    }

    @PostMapping("/authorizations")
    public AuthorizationResponse authorize(@RequestHeader("X-Transaction-Id") String transactionHeader,
                                           @RequestHeader("Idempotency-Key") String idempotencyKey,
                                           @Valid @RequestBody AuthorizationRequest request) {
        requireSame(transactionHeader, request.transactionId(), "X-Transaction-Id");
        requireSame(idempotencyKey, request.transactionId(), "Idempotency-Key");
        return authorizations.authorize(request);
    }

    @PostMapping("/authorizations/{transactionId}/otp")
    public AuthorizationResponse otp(@PathVariable UUID transactionId,
                                     @RequestHeader("X-Transaction-Id") String transactionHeader,
                                     @RequestHeader("Idempotency-Key") String idempotencyKey,
                                     @Valid @RequestBody OtpRequest request) {
        requireSame(transactionHeader, transactionId, "X-Transaction-Id");
        requireSame(idempotencyKey, transactionId, "Idempotency-Key");
        return authorizations.validateOtp(transactionId, request.otp());
    }

    @GetMapping("/authorizations/{transactionId}")
    public AuthorizationResponse get(@PathVariable UUID transactionId) {
        return authorizations.get(transactionId);
    }

    @PostMapping("/captures/{transactionId}")
    public TransactionStatusResponse capture(@PathVariable UUID transactionId,
                                             @RequestHeader("X-Transaction-Id") String transactionHeader,
                                             @RequestHeader("Idempotency-Key") String idempotencyKey,
                                             @Valid @RequestBody CaptureRequest request) {
        requireSame(transactionHeader, transactionId, "X-Transaction-Id");
        requireSame(idempotencyKey, transactionId, "Idempotency-Key");
        return operations.capture(transactionId, request.amountCents());
    }

    @PostMapping("/reversals/{transactionId}")
    public TransactionStatusResponse reverse(@PathVariable UUID transactionId,
                                             @RequestHeader("X-Transaction-Id") String transactionHeader,
                                             @RequestHeader("Idempotency-Key") String idempotencyKey,
                                             @Valid @RequestBody CancellationRequest request) {
        requireSame(transactionHeader, transactionId, "X-Transaction-Id");
        requireSame(idempotencyKey, transactionId, "Idempotency-Key");
        return operations.reverse(transactionId);
    }

    @PostMapping("/refunds")
    public RefundResponse refund(@RequestHeader("X-Transaction-Id") String transactionHeader,
                                 @RequestHeader("Idempotency-Key") String idempotencyKey,
                                 @Valid @RequestBody RefundRequest request) {
        requireSame(transactionHeader, request.transactionId(), "X-Transaction-Id");
        requireSame(idempotencyKey, request.refundId(), "Idempotency-Key");
        return operations.refund(request);
    }

    /** Journal d'un jour comptable UTC, page par page (réconciliation). */
    @GetMapping("/ledger")
    public LedgerPageResponse ledger(@RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "100") int size) {
        return ledger.forDay(date, page, size);
    }

    /** L'en-tête doit être un UUID identique à l'identifiant attendu (contrat : même valeur dans le chemin, le corps et l'en-tête). */
    private static void requireSame(String header, UUID expected, String name) {
        try {
            if (!UUID.fromString(header).equals(expected)) {
                throw Errors.validation(name + " doit être identique à l'identifiant de la requête");
            }
        } catch (IllegalArgumentException e) {
            throw Errors.validation(name + " doit être un UUID");
        }
    }
}
