package com.bankati.issuer.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.AmountRequest;
import com.bankati.issuer.dto.CreateAccountRequest;
import com.bankati.issuer.dto.IntegrityResponse;
import com.bankati.issuer.dto.LedgerEntryView;
import com.bankati.issuer.dto.PageView;
import com.bankati.issuer.security.JwtVerifier;
import com.bankati.issuer.service.AccountService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/issuer/accounts")
@Tag(name = "Comptes")
@SecurityRequirement(name = "bearerAuth")
public class AccountController {

    private final AccountService accounts;
    private final JwtVerifier jwt;

    public AccountController(AccountService accounts, JwtVerifier jwt) {
        this.accounts = accounts;
        this.jwt = jwt;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse create(@RequestHeader(value = "Authorization", required = false) String authorization,
                                  @Valid @RequestBody CreateAccountRequest request) {
        return accounts.create(jwt.authenticate(authorization), request);
    }

    /** Un CLIENT voit ses comptes ; un agent ou un administrateur précise holderId. */
    @GetMapping
    public List<AccountResponse> list(@RequestHeader(value = "Authorization", required = false) String authorization,
                                      @RequestParam(required = false) UUID holderId) {
        return accounts.list(jwt.authenticate(authorization), holderId);
    }

    @GetMapping("/{id}")
    public AccountResponse get(@RequestHeader(value = "Authorization", required = false) String authorization,
                               @PathVariable UUID id) {
        return accounts.get(jwt.authenticate(authorization), id);
    }

    /** Dépôt d'espèces par un agent. */
    @PostMapping("/{id}/deposit")
    public AccountResponse deposit(@RequestHeader(value = "Authorization", required = false) String authorization,
                                   @PathVariable UUID id, @Valid @RequestBody AmountRequest request) {
        return accounts.deposit(jwt.authenticate(authorization), id, request.amountCents());
    }

    @GetMapping("/{id}/ledger")
    public PageView<LedgerEntryView> ledger(@RequestHeader(value = "Authorization", required = false) String authorization,
                                            @PathVariable UUID id,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "50") int size) {
        return accounts.ledger(jwt.authenticate(authorization), id, page, size);
    }

    /** Contrôle « solde = somme du journal » (agent ou administrateur). */
    @GetMapping("/{id}/integrity")
    public IntegrityResponse integrity(@RequestHeader(value = "Authorization", required = false) String authorization,
                                       @PathVariable UUID id) {
        return accounts.integrity(jwt.authenticate(authorization), id);
    }
}
