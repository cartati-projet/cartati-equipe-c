package com.bankati.issuer.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.LedgerEntry;
import com.bankati.issuer.domain.LedgerType;
import com.bankati.issuer.dto.IntegrityResponse;
import com.bankati.issuer.dto.LedgerEntryView;
import com.bankati.issuer.dto.LedgerItem;
import com.bankati.issuer.dto.LedgerPageResponse;
import com.bankati.issuer.dto.LedgerRow;
import com.bankati.issuer.dto.PageView;
import com.bankati.issuer.exception.Errors;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.LedgerEntryRepository;

/** Journal comptable : écriture (appelée dans la transaction de l'opération) et lectures. */
@Service
public class LedgerService {

    private final LedgerEntryRepository entries;
    private final AccountRepository accounts;
    private final Clock clock;

    public LedgerService(LedgerEntryRepository entries, AccountRepository accounts, Clock clock) {
        this.entries = entries;
        this.accounts = accounts;
        this.clock = clock;
    }

    /**
     * Écrit une ligne. À appeler dans la MÊME transaction que la modification du solde :
     * si l'une échoue, l'autre est annulée, donc le journal et le solde ne divergent jamais.
     */
    public void record(Account account, UUID transactionId, UUID refId, LedgerType type, long amountCents,
                       long balanceDelta, long reservedDelta, Instant now) {
        entries.save(new LedgerEntry(account.getId(), transactionId, refId, type, amountCents,
                balanceDelta, reservedDelta, now));
    }

    @Transactional(readOnly = true)
    public PageView<LedgerEntryView> forAccount(UUID accountId, int page, int size) {
        Page<LedgerEntry> result = entries.findByAccountIdOrderByCreatedAtDesc(accountId,
                PageRequest.of(Math.max(page, 0), clampSize(size, 100)));
        return new PageView<>(result.map(LedgerEntryView::from).getContent(), result.getNumber(),
                result.getSize(), result.getTotalElements());
    }

    /** Journal d'un jour comptable UTC pour la réconciliation (captures et remboursements). */
    @Transactional(readOnly = true)
    public LedgerPageResponse forDay(LocalDate date, int page, int size) {
        if (page < 0 || size < 1 || size > 500) {
            throw Errors.validation("page doit être >= 0 et size entre 1 et 500");
        }
        Instant from = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Page<LedgerRow> rows = entries.findRows(Set.of(LedgerType.CAPTURE, LedgerType.REFUND), from, to,
                PageRequest.of(page, size));
        List<LedgerItem> items = rows.getContent().stream().map(LedgerItem::from).toList();
        return new LedgerPageResponse(date, page, size, rows.getTotalElements(),
                entries.sumAmount(LedgerType.CAPTURE, from, to), entries.sumAmount(LedgerType.REFUND, from, to), items);
    }

    /** Invariant : le solde et la provision d'un compte égalent la somme des variations du journal. */
    @Transactional(readOnly = true)
    public IntegrityResponse integrity(UUID accountId) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> Errors.notFound("ACCOUNT_NOT_FOUND", "Compte introuvable"));
        long ledgerBalance = entries.sumBalanceDelta(accountId);
        long ledgerReserved = entries.sumReservedDelta(accountId);
        return new IntegrityResponse(accountId, account.getBalanceCents(), ledgerBalance,
                account.getReservedCents(), ledgerReserved,
                account.getBalanceCents() == ledgerBalance && account.getReservedCents() == ledgerReserved);
    }

    private static int clampSize(int size, int fallback) {
        if (size < 1) {
            return fallback;
        }
        return Math.min(size, 200);
    }
}
