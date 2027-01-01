package com.bankati.issuer.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AccountKind;
import com.bankati.issuer.domain.Holder;
import com.bankati.issuer.domain.LedgerType;
import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.CreateAccountRequest;
import com.bankati.issuer.dto.IntegrityResponse;
import com.bankati.issuer.dto.LedgerEntryView;
import com.bankati.issuer.dto.PageView;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.security.AuthenticatedUser;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final AccessService access;
    private final LedgerService ledger;
    private final Clock clock;

    public AccountService(AccountRepository accounts, AccessService access, LedgerService ledger, Clock clock) {
        this.accounts = accounts;
        this.access = access;
        this.ledger = ledger;
        this.clock = clock;
    }

    @Transactional
    public AccountResponse create(AuthenticatedUser user, CreateAccountRequest request) {
        access.requireStaff(user);
        Holder holder = access.holder(request.holderId(), user);
        Instant now = clock.instant();
        String currency = request.currency() == null ? "MAD" : request.currency();
        Account account = accounts.save(new Account(holder.getId(), AccountKind.MAIN, currency, now));
        long deposit = request.initialDepositCents() == null ? 0 : request.initialDepositCents();
        if (deposit > 0) {
            account.credit(deposit);
            ledger.record(account, null, UUID.randomUUID(), LedgerType.DEPOSIT, deposit, deposit, 0, now);
        }
        return AccountResponse.from(account);
    }

    /** Dépôt d'espèces par un agent (alimente le compte pour la démonstration). */
    @Transactional
    public AccountResponse deposit(AuthenticatedUser user, UUID accountId, long amountCents) {
        access.requireStaff(user);
        Account account = accounts.lockById(accountId)
                .orElseThrow(() -> Errors.notFound("ACCOUNT_NOT_FOUND", "Compte introuvable"));
        Instant now = clock.instant();
        account.credit(amountCents);
        ledger.record(account, null, UUID.randomUUID(), LedgerType.DEPOSIT, amountCents, amountCents, 0, now);
        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> list(AuthenticatedUser user, UUID holderId) {
        Holder holder;
        if (user.isStaff()) {
            if (holderId == null) {
                throw Errors.validation("holderId est obligatoire pour un agent");
            }
            holder = access.holder(holderId, user);
        } else {
            holder = access.holderOfUser(user);
        }
        return accounts.findByHolderId(holder.getId()).stream().map(AccountResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse get(AuthenticatedUser user, UUID accountId) {
        return AccountResponse.from(access.account(accountId, user));
    }

    @Transactional(readOnly = true)
    public PageView<LedgerEntryView> ledger(AuthenticatedUser user, UUID accountId, int page, int size) {
        access.account(accountId, user);
        return ledger.forAccount(accountId, page, size);
    }

    @Transactional(readOnly = true)
    public IntegrityResponse integrity(AuthenticatedUser user, UUID accountId) {
        access.requireStaff(user);
        return ledger.integrity(accountId);
    }
}
