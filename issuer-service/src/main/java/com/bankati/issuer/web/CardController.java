package com.bankati.issuer.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.AmountRequest;
import com.bankati.issuer.dto.CardCreatedResponse;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.CreateCardRequest;
import com.bankati.issuer.dto.UpdateLimitsRequest;
import com.bankati.issuer.dto.WalletEnrollmentResponse;
import com.bankati.issuer.security.JwtVerifier;
import com.bankati.issuer.service.CardService;
import com.bankati.issuer.service.WalletService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/issuer/cards")
@Tag(name = "Cartes")
@SecurityRequirement(name = "bearerAuth")
public class CardController {

    private final CardService cards;
    private final JwtVerifier jwt;
    private final WalletService wallet;

    public CardController(CardService cards, JwtVerifier jwt, WalletService wallet) {
        this.cards = cards;
        this.jwt = jwt;
        this.wallet = wallet;
    }

    /** Crée une carte (classique, prépayée ou virtuelle). Le numéro complet et le CVV ne sont donnés qu'ici, une seule fois. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CardCreatedResponse create(@RequestHeader(value = "Authorization", required = false) String authorization,
                                      @Valid @RequestBody CreateCardRequest request) {
        return cards.create(jwt.authenticate(authorization), request);
    }

    /** Liste masquée : le CLIENT voit ses cartes, l'agent précise éventuellement holderId. */
    @GetMapping
    public List<CardResponse> list(@RequestHeader(value = "Authorization", required = false) String authorization,
                                   @RequestParam(required = false) UUID holderId) {
        return cards.list(jwt.authenticate(authorization), holderId);
    }

    @GetMapping("/{id}")
    public CardResponse get(@RequestHeader(value = "Authorization", required = false) String authorization,
                            @PathVariable UUID id) {
        return cards.get(jwt.authenticate(authorization), id);
    }

    @PostMapping("/{id}/activate")
    public CardResponse activate(@RequestHeader(value = "Authorization", required = false) String authorization,
                                 @PathVariable UUID id) {
        return cards.activate(jwt.authenticate(authorization), id);
    }

    /** Opposition. */
    @PostMapping("/{id}/block")
    public CardResponse block(@RequestHeader(value = "Authorization", required = false) String authorization,
                              @PathVariable UUID id) {
        return cards.block(jwt.authenticate(authorization), id);
    }

    /** Déblocage (agent ou administrateur). */
    @PostMapping("/{id}/unblock")
    public CardResponse unblock(@RequestHeader(value = "Authorization", required = false) String authorization,
                                @PathVariable UUID id) {
        return cards.unblock(jwt.authenticate(authorization), id);
    }

    @PutMapping("/{id}/limits")
    public CardResponse limits(@RequestHeader(value = "Authorization", required = false) String authorization,
                               @PathVariable UUID id, @Valid @RequestBody UpdateLimitsRequest request) {
        return cards.updateLimits(jwt.authenticate(authorization), id, request);
    }

    /** Recharge d'une carte prépayée depuis le compte principal du porteur. */
    @PostMapping("/{id}/topup")
    public AccountResponse topUp(@RequestHeader(value = "Authorization", required = false) String authorization,
                                 @PathVariable UUID id, @Valid @RequestBody AmountRequest request) {
        return cards.topUp(jwt.authenticate(authorization), id, request.amountCents());
    }

    @PostMapping("/{id}/wallet")
    public WalletEnrollmentResponse addToWallet(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                @PathVariable UUID id) {
        return wallet.enroll(jwt.authenticate(authorization), id);
    }

    @DeleteMapping("/{id}/wallet")
    public CardResponse removeFromWallet(@RequestHeader(value = "Authorization", required = false) String authorization,
                                         @PathVariable UUID id) {
        return wallet.remove(jwt.authenticate(authorization), id);
    }
}
