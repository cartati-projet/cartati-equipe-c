package com.bankati.issuer.config;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Holder;
import com.bankati.issuer.domain.Role;
import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.CardCreatedResponse;
import com.bankati.issuer.dto.CreateAccountRequest;
import com.bankati.issuer.dto.CreateCardRequest;
import com.bankati.issuer.repository.HolderRepository;
import com.bankati.issuer.security.AuthenticatedUser;
import com.bankati.issuer.service.AccountService;
import com.bankati.issuer.service.CardCrypto;
import com.bankati.issuer.service.CardService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Jeu de cartes de test pour les démonstrations et les scénarios de bout en bout avec les équipes A et B.
 * Actif seulement avec ISSUER_SEED_ENABLED=true (jamais en production).
 * Les numéros ne sont PAS écrits dans les logs : ils sont lus via GET /api/issuer/dev/test-cards (agent ou admin).
 */
@Component
@ConditionalOnProperty(prefix = "issuer.seed", name = "enabled", havingValue = "true")
public class DevDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataLoader.class);

    private final HolderRepository holders;
    private final AccountService accounts;
    private final CardService cards;
    private final CardCrypto crypto;
    private final DevTestCards registry;
    private final IssuerProperties props;
    private final Clock clock;
    private final TransactionTemplate tx;

    @PersistenceContext
    private EntityManager em;

    public DevDataLoader(HolderRepository holders, AccountService accounts, CardService cards, CardCrypto crypto,
                         DevTestCards registry, IssuerProperties props, Clock clock,
                         PlatformTransactionManager transactionManager) {
        this.holders = holders;
        this.accounts = accounts;
        this.cards = cards;
        this.crypto = crypto;
        this.registry = registry;
        this.props = props;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        tx.executeWithoutResult(status -> seed());
    }

    private void seed() {
        AuthenticatedUser admin = new AuthenticatedUser(UUID.randomUUID(), Role.ADMIN);
        String configured = props.seed().clientUserId();
        UUID userId = (configured == null || configured.isBlank()) ? UUID.randomUUID() : UUID.fromString(configured);
        if (holders.findByUserId(userId).isPresent()) {
            log.info("Jeu de test déjà présent : rien à créer (les numéros ne sont pas relisibles, repartir d'une base vide)");
            return;
        }
        Holder holder = holders.save(new Holder(userId, "Porteur de test", clock.instant()));

        AccountResponse rich = accounts.create(admin, new CreateAccountRequest(holder.getId(), "MAD", 1_000_000L));
        AccountResponse poor = accounts.create(admin, new CreateAccountRequest(holder.getId(), "MAD", 500L));

        List<DevTestCards.Entry> entries = new ArrayList<>();
        CardCreatedResponse ok = activate(cards.create(admin, classic(rich, null)));
        entries.add(entry("OK", ok, "Solde 10 000,00 : paiement réussi, capture, remboursement"));

        CardCreatedResponse poorCard = activate(cards.create(admin, classic(poor, null)));
        entries.add(entry("POOR", poorCard, "Solde 5,00 : refus SOLDE_INSUFFISANT au-dessus de 500 centimes"));

        CardCreatedResponse expired = activate(cards.create(admin, classic(rich, null)));
        em.flush();
        em.createNativeQuery("update card set expiry_month = 1, expiry_year = 2020 where id = :id")
                .setParameter("id", expired.card().id()).executeUpdate();
        entries.add(new DevTestCards.Entry("EXPIRED", expired.number(), 1, 2020,
                cardsCvv(expired, 1, 2020), "Refus CARTE_EXPIREE"));

        CardCreatedResponse blocked = activate(cards.create(admin, classic(rich, null)));
        cards.block(admin, blocked.card().id());
        entries.add(entry("BLOCKED", blocked, "Refus CARTE_BLOQUEE"));

        CardCreatedResponse limit = activate(cards.create(admin, classic(rich, 1_000L)));
        entries.add(entry("LIMIT", limit, "Plafond par transaction 10,00 : refus PLAFOND_DEPASSE au-dessus de 1000 centimes"));

        CardCreatedResponse prepaid = activate(cards.create(admin, new CreateCardRequest(CardType.PREPAID, null,
                holder.getId(), 5_000L, null, null, null, null, null, null, null)));
        entries.add(entry("PREPAID", prepaid, "Carte prépayée rechargée de 50,00 : recharge et paiement simultanés"));

        Instant validUntil = clock.instant().plus(30, ChronoUnit.MINUTES);
        CardCreatedResponse virtual = cards.create(admin, new CreateCardRequest(CardType.VIRTUAL, null, null, null,
                ok.card().id(), validUntil, 20_000L, false, null, null, null));
        entries.add(entry("VIRTUAL", virtual, "Carte virtuelle valable 30 minutes, maximum 200,00 : expire pendant la démonstration"));

        registry.set(entries);
        log.info("Jeu de test créé : {} cartes (lisibles via /api/issuer/dev/test-cards)", entries.size());
    }

    private CreateCardRequest classic(AccountResponse account, Long perTx) {
        // Plafond par transaction réduit pour la carte LIMIT ; journalier et mensuel restent larges.
        return new CreateCardRequest(CardType.CLASSIC, account.id(), null, null, null, null, null, null,
                perTx, perTx == null ? null : 50_000L, perTx == null ? null : 500_000L);
    }

    private CardCreatedResponse activate(CardCreatedResponse created) {
        cards.activate(new AuthenticatedUser(UUID.randomUUID(), Role.ADMIN), created.card().id());
        return created;
    }

    private static DevTestCards.Entry entry(String label, CardCreatedResponse c, String hint) {
        return new DevTestCards.Entry(label, c.number(), c.card().expiryMonth(), c.card().expiryYear(), c.cvv(), hint);
    }

    private String cardsCvv(CardCreatedResponse c, int month, int year) {
        // Le CVV dépend de la date d'expiration : on le recalcule pour la date modifiée.
        return crypto.cvv(c.number(), month, year);
    }
}
