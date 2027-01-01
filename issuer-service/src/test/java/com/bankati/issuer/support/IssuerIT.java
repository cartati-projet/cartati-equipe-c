package com.bankati.issuer.support;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.domain.Holder;
import com.bankati.issuer.domain.Role;
import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.AuthorizationRequest;
import com.bankati.issuer.dto.CardCreatedResponse;
import com.bankati.issuer.dto.CreateAccountRequest;
import com.bankati.issuer.dto.CreateCardRequest;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.HolderRepository;
import com.bankati.issuer.security.AuthenticatedUser;
import com.bankati.issuer.service.AccountService;
import com.bankati.issuer.service.AuthorizationService;
import com.bankati.issuer.service.CardService;
import com.bankati.issuer.service.LedgerService;
import com.bankati.issuer.service.OtpOutbox;
import com.bankati.issuer.service.PaymentOperationsService;

/**
 * Base des tests d'intégration : vraie base (H2 en mode PostgreSQL, mêmes migrations Flyway), vrais services.
 * Chaque test crée ses propres porteur, compte et carte : les tests ne dépendent pas les uns des autres.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestBeans.class)
public abstract class IssuerIT {

    protected static final AuthenticatedUser ADMIN = new AuthenticatedUser(UUID.randomUUID(), Role.ADMIN);
    protected static final UUID MERCHANT = UUID.fromString("9c1d5e7a-2b3f-4a68-b0d1-7e4f5a6b8c90");

    @Autowired protected HolderRepository holders;
    @Autowired protected AccountRepository accountRepository;
    @Autowired protected AccountService accounts;
    @Autowired protected CardService cards;
    @Autowired protected AuthorizationService authorizations;
    @Autowired protected PaymentOperationsService operations;
    @Autowired protected LedgerService ledger;
    @Autowired protected OtpOutbox outbox;
    @Autowired protected TestClock clock;
    @Autowired protected TestBeans.StubWalletTokenizer tokenizer;
    @Autowired protected com.bankati.issuer.service.WalletService walletService;

    @BeforeEach
    void resetClock() {
        clock.set(TestBeans.BASE_TIME);
    }

    /** Porteur + compte principal + carte classique active. */
    protected Fixture fixture(long balanceCents) {
        Holder holder = holders.save(new Holder(UUID.randomUUID(), "Porteur de test", clock.instant()));
        AccountResponse account = accounts.create(ADMIN, new CreateAccountRequest(holder.getId(), "MAD", balanceCents));
        CardCreatedResponse card = cards.create(ADMIN, new CreateCardRequest(CardType.CLASSIC, account.id(), null,
                null, null, null, null, null, null, null, null));
        cards.activate(ADMIN, card.card().id());
        return new Fixture(holder, account, card);
    }

    protected AuthorizationRequest auth(UUID transactionId, CardCreatedResponse card, long amountCents, Channel channel) {
        return new AuthorizationRequest(transactionId, MERCHANT, "MA", amountCents, "MAD", channel,
                new AuthorizationRequest.CardData(card.number(), card.card().expiryMonth(), card.card().expiryYear(),
                        card.cvv()), clock.instant());
    }

    protected Account account(UUID id) {
        return accountRepository.findById(id).orElseThrow();
    }

    public record Fixture(Holder holder, AccountResponse account, CardCreatedResponse card) {
    }
}
