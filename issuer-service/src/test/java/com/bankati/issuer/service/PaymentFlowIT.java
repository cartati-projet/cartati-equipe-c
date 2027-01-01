package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.bankati.issuer.domain.AuthStatus;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.domain.DeclineCode;
import com.bankati.issuer.dto.AuthorizationRequest;
import com.bankati.issuer.dto.AuthorizationResponse;
import com.bankati.issuer.dto.CardCreatedResponse;
import com.bankati.issuer.dto.CreateCardRequest;
import com.bankati.issuer.dto.RefundRequest;
import com.bankati.issuer.exception.ApiException;
import com.bankati.issuer.support.IssuerIT;

/** Parcours métier complet sur une vraie base : autorisation, capture, annulation, remboursement. */
class PaymentFlowIT extends IssuerIT {

    @Test
    void terminal_payment_holds_funds_then_capture_debits_once() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();

        AuthorizationResponse r = authorizations.authorize(auth(tx, f.card(), 30_00, Channel.TERMINAL));
        assertThat(r.status()).isEqualTo(AuthStatus.AUTORISEE);
        assertThat(r.authorizationCode()).isNotBlank();
        assertThat(account(f.account().id()).getReservedCents()).isEqualTo(30_00);
        assertThat(account(f.account().id()).getBalanceCents()).isEqualTo(100_00);

        operations.capture(tx, 30_00);
        operations.capture(tx, 30_00); // rejeu : aucun second débit
        assertThat(account(f.account().id()).getBalanceCents()).isEqualTo(70_00);
        assertThat(account(f.account().id()).getReservedCents()).isZero();
        assertThat(ledger.integrity(f.account().id()).consistent()).isTrue();
    }

    @Test
    void same_authorization_sent_twice_gives_the_same_answer_and_one_hold() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        AuthorizationResponse first = authorizations.authorize(auth(tx, f.card(), 40_00, Channel.TERMINAL));
        AuthorizationResponse second = authorizations.authorize(auth(tx, f.card(), 40_00, Channel.TERMINAL));

        assertThat(second.authorizationCode()).isEqualTo(first.authorizationCode());
        assertThat(account(f.account().id()).getReservedCents()).isEqualTo(40_00);
    }

    @Test
    void same_id_with_a_different_amount_is_an_idempotency_conflict() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        authorizations.authorize(auth(tx, f.card(), 40_00, Channel.TERMINAL));
        assertThatThrownBy(() -> authorizations.authorize(auth(tx, f.card(), 41_00, Channel.TERMINAL)))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("IDEMPOTENCY_CONFLICT");
    }

    @Test
    void insufficient_balance_is_declined_without_any_hold() {
        Fixture f = fixture(10_00);
        AuthorizationResponse r = authorizations.authorize(auth(UUID.randomUUID(), f.card(), 50_00, Channel.TERMINAL));
        assertThat(r.status()).isEqualTo(AuthStatus.REFUSEE);
        assertThat(r.declineCode()).isEqualTo(DeclineCode.SOLDE_INSUFFISANT);
        assertThat(account(f.account().id()).getReservedCents()).isZero();
    }

    @Test
    void reversal_releases_the_hold_and_blocks_a_later_capture() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        authorizations.authorize(auth(tx, f.card(), 60_00, Channel.TERMINAL));

        assertThat(operations.reverse(tx).status()).isEqualTo(AuthStatus.ANNULEE);
        assertThat(operations.reverse(tx).status()).isEqualTo(AuthStatus.ANNULEE); // idempotent
        assertThat(account(f.account().id()).getReservedCents()).isZero();
        assertThatThrownBy(() -> operations.capture(tx, 60_00))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("INVALID_STATE_TRANSITION");
    }

    @Test
    void reversal_arriving_before_the_authorization_makes_the_late_authorization_harmless() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();

        assertThat(operations.reverse(tx).status()).isEqualTo(AuthStatus.ANNULEE);
        AuthorizationResponse late = authorizations.authorize(auth(tx, f.card(), 50_00, Channel.TERMINAL));

        assertThat(late.status()).isEqualTo(AuthStatus.ANNULEE);
        assertThat(account(f.account().id()).getReservedCents()).isZero();
        assertThat(account(f.account().id()).getBalanceCents()).isEqualTo(100_00);
    }

    @Test
    void capture_with_a_different_amount_is_refused() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        authorizations.authorize(auth(tx, f.card(), 50_00, Channel.TERMINAL));
        assertThatThrownBy(() -> operations.capture(tx, 49_00)).isInstanceOf(ApiException.class);
        assertThat(account(f.account().id()).getBalanceCents()).isEqualTo(100_00);
    }

    @Test
    void refund_is_idempotent_on_refund_id_and_capped_at_the_captured_amount() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        authorizations.authorize(auth(tx, f.card(), 50_00, Channel.TERMINAL));
        operations.capture(tx, 50_00);

        UUID refundId = UUID.randomUUID();
        operations.refund(new RefundRequest(refundId, tx, 20_00L));
        operations.refund(new RefundRequest(refundId, tx, 20_00L)); // même remboursement rejoué
        assertThat(account(f.account().id()).getBalanceCents()).isEqualTo(70_00);

        assertThatThrownBy(() -> operations.refund(new RefundRequest(UUID.randomUUID(), tx, 40_00L)))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode()).isEqualTo("REFUND_EXCEEDS_CAPTURED");
        assertThat(ledger.integrity(f.account().id()).consistent()).isTrue();
    }

    @Test
    void unknown_card_wrong_cvv_and_blocked_card_are_declined_with_distinct_codes() {
        Fixture f = fixture(100_00);
        var good = f.card();

        var wrongCvv = new CardCreatedResponse(good.card(), good.number(), "000".equals(good.cvv()) ? "111" : "000");
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), wrongCvv, 10_00, Channel.TERMINAL)).declineCode())
                .isEqualTo(DeclineCode.SUSPICION_FRAUDE);

        var unknown = new CardCreatedResponse(good.card(), "4999999999999999", good.cvv());
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), unknown, 10_00, Channel.TERMINAL)).declineCode())
                .isEqualTo(DeclineCode.CARTE_BLOQUEE);

        cards.block(ADMIN, good.card().id());
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), good, 10_00, Channel.TERMINAL)).declineCode())
                .isEqualTo(DeclineCode.CARTE_BLOQUEE);
    }

    @Test
    void wallet_payment_needs_no_cvv_but_an_active_wallet_while_other_channels_always_need_it() {
        Fixture f = fixture(100_00);
        var card = f.card();
        var data = new AuthorizationRequest.CardData(card.number(), card.card().expiryMonth(), card.card().expiryYear(), null);
        java.util.function.Function<Channel, AuthorizationRequest> noCvv = ch -> new AuthorizationRequest(UUID.randomUUID(),
                MERCHANT, "MA", 10_00L, "MAD", ch, data, clock.instant());

        // Sans CVV, hors portefeuille : refusé comme une donnée de carte incohérente.
        assertThat(authorizations.authorize(noCvv.apply(Channel.TERMINAL)).declineCode()).isEqualTo(DeclineCode.SUSPICION_FRAUDE);

        // Portefeuille non activé : refusé.
        assertThat(authorizations.authorize(noCvv.apply(Channel.WALLET)).status()).isEqualTo(AuthStatus.REFUSEE);

        // Portefeuille activé : accepté sans CVV.
        cards.addToWallet(ADMIN, card.card().id());
        assertThat(authorizations.authorize(noCvv.apply(Channel.WALLET)).status()).isEqualTo(AuthStatus.AUTORISEE);
    }

    @Test
    void adding_to_the_wallet_gives_a_token_once_and_removing_it_revokes_the_token() {
        Fixture f = fixture(100_00);
        UUID cardId = f.card().card().id();

        var enrolled = walletService.enroll(ADMIN, cardId);
        assertThat(enrolled.walletToken()).startsWith("wt_test_");
        assertThat(enrolled.card().walletActive()).isTrue();
        // Le coffre a reçu le vrai numéro, l'émetteur ne garde que l'état « portefeuille actif ».
        assertThat(tokenizer.lastPan).isEqualTo(f.card().number());
        assertThat(enrolled.toString()).doesNotContain(enrolled.walletToken());

        assertThat(walletService.remove(ADMIN, cardId).walletActive()).isFalse();
        assertThat(tokenizer.revoked).contains(cardId);
    }

    @Test
    void if_the_token_service_is_down_the_wallet_is_not_activated() {
        Fixture f = fixture(100_00);
        tokenizer.down = true;
        assertThatThrownBy(() -> walletService.enroll(ADMIN, f.card().card().id())).isInstanceOf(ApiException.class);
        tokenizer.down = false;

        var data = new AuthorizationRequest.CardData(f.card().number(), f.card().card().expiryMonth(),
                f.card().card().expiryYear(), null);
        var wallet = new AuthorizationRequest(UUID.randomUUID(), MERCHANT, "MA", 10_00L, "MAD", Channel.WALLET, data, clock.instant());
        assertThat(authorizations.authorize(wallet).status()).isEqualTo(AuthStatus.REFUSEE);
    }

    @Test
    void per_transaction_limit_is_enforced() {
        Fixture f = fixture(10_000_00);
        CardCreatedResponse tight = cards.create(ADMIN, new CreateCardRequest(CardType.CLASSIC, f.account().id(), null,
                null, null, null, null, null, 100_00L, 500_00L, 1_000_00L));
        cards.activate(ADMIN, tight.card().id());
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), tight, 150_00, Channel.TERMINAL)).declineCode())
                .isEqualTo(DeclineCode.PLAFOND_DEPASSE);
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), tight, 100_00, Channel.TERMINAL)).status())
                .isEqualTo(AuthStatus.AUTORISEE);
    }

    @Test
    void online_payment_requires_the_otp_and_the_right_code_authorizes() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        AuthorizationResponse r = authorizations.authorize(auth(tx, f.card(), 25_00, Channel.ONLINE));
        assertThat(r.status()).isEqualTo(AuthStatus.EN_ATTENTE);
        assertThat(r.otpRequired()).isTrue();
        assertThat(account(f.account().id()).getReservedCents()).isZero();

        String code = outbox.pendingFor(f.holder().getId(), clock.instant()).get(0).code();
        AuthorizationResponse ok = authorizations.validateOtp(tx, code);
        assertThat(ok.status()).isEqualTo(AuthStatus.AUTORISEE);
        assertThat(account(f.account().id()).getReservedCents()).isEqualTo(25_00);
    }

    @Test
    void a_wrong_otp_is_refused_immediately_with_no_second_chance() {
        Fixture f = fixture(100_00);
        UUID tx = UUID.randomUUID();
        authorizations.authorize(auth(tx, f.card(), 25_00, Channel.ONLINE));
        String code = outbox.pendingFor(f.holder().getId(), clock.instant()).get(0).code();
        String wrong = "000000".equals(code) ? "111111" : "000000";

        AuthorizationResponse r = authorizations.validateOtp(tx, wrong);
        assertThat(r.status()).isEqualTo(AuthStatus.REFUSEE);
        assertThat(r.declineCode()).isEqualTo(DeclineCode.OTP_INVALIDE);
        // Même avec le bon code ensuite, la transaction reste refusée (réponse rejouée), et rien n'est réservé.
        assertThat(authorizations.validateOtp(tx, code).status()).isEqualTo(AuthStatus.REFUSEE);
        assertThat(account(f.account().id()).getReservedCents()).isZero();
    }

    @Test
    void virtual_card_expires_at_the_exact_instant() {
        Fixture f = fixture(100_00);
        var validUntil = clock.instant().plus(Duration.ofHours(2));
        CardCreatedResponse virtual = cards.create(ADMIN, new CreateCardRequest(CardType.VIRTUAL, null, null, null,
                f.card().card().id(), validUntil, 50_00L, false, null, null, null));

        clock.set(validUntil.minusSeconds(1));
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), virtual, 10_00, Channel.TERMINAL)).status())
                .isEqualTo(AuthStatus.AUTORISEE);

        clock.set(validUntil); // 12:00:00 pile : déjà expirée
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), virtual, 10_00, Channel.TERMINAL)).declineCode())
                .isEqualTo(DeclineCode.CARTE_EXPIREE);

        clock.set(validUntil.plusSeconds(1));
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), virtual, 10_00, Channel.TERMINAL)).declineCode())
                .isEqualTo(DeclineCode.CARTE_EXPIREE);
    }

    @Test
    void refund_still_credits_the_account_after_the_card_has_expired() {
        Fixture f = fixture(100_00);
        var validUntil = clock.instant().plus(Duration.ofHours(2));
        CardCreatedResponse virtual = cards.create(ADMIN, new CreateCardRequest(CardType.VIRTUAL, null, null, null,
                f.card().card().id(), validUntil, 50_00L, false, null, null, null));
        UUID tx = UUID.randomUUID();
        authorizations.authorize(auth(tx, virtual, 30_00, Channel.TERMINAL));
        operations.capture(tx, 30_00);

        clock.set(validUntil.plus(Duration.ofDays(1)));
        operations.refund(new RefundRequest(UUID.randomUUID(), tx, 30_00L));
        assertThat(account(f.account().id()).getBalanceCents()).isEqualTo(100_00);
    }

    @Test
    void single_use_virtual_card_is_closed_after_capture() {
        Fixture f = fixture(100_00);
        var validUntil = clock.instant().plus(Duration.ofHours(2));
        CardCreatedResponse virtual = cards.create(ADMIN, new CreateCardRequest(CardType.VIRTUAL, null, null, null,
                f.card().card().id(), validUntil, 50_00L, true, null, null, null));
        UUID tx = UUID.randomUUID();
        authorizations.authorize(auth(tx, virtual, 20_00, Channel.TERMINAL));
        operations.capture(tx, 20_00);
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), virtual, 5_00, Channel.TERMINAL)).declineCode())
                .isEqualTo(DeclineCode.CARTE_BLOQUEE);
    }

    @Test
    void prepaid_card_pays_only_from_its_own_balance() {
        Fixture f = fixture(100_00);
        CardCreatedResponse prepaid = cards.create(ADMIN, new CreateCardRequest(CardType.PREPAID, null,
                f.holder().getId(), 20_00L, null, null, null, null, null, null, null));
        cards.activate(ADMIN, prepaid.card().id());

        assertThat(account(f.account().id()).getBalanceCents()).isEqualTo(80_00);
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), prepaid, 50_00, Channel.TERMINAL)).declineCode())
                .isEqualTo(DeclineCode.SOLDE_INSUFFISANT);
        assertThat(authorizations.authorize(auth(UUID.randomUUID(), prepaid, 20_00, Channel.TERMINAL)).status())
                .isEqualTo(AuthStatus.AUTORISEE);
    }
}
