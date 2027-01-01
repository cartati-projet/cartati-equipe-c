package com.bankati.reconciliation.support;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.bankati.reconciliation.domain.Discrepancy;
import com.bankati.reconciliation.domain.DiscrepancyKind;
import com.bankati.reconciliation.repository.ClearingBatchRepository;
import com.bankati.reconciliation.repository.DiscrepancyRepository;
import com.bankati.reconciliation.repository.ReconciliationRunRepository;
import com.bankati.reconciliation.service.ClearingFileService;
import com.bankati.reconciliation.service.ReconciliationService;
import com.bankati.reconciliation.support.ClearingFixtures.Row;

/** Base des tests d'intégration : vraie base (H2 en mode PostgreSQL), vrais services, journal de l'émetteur simulé. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestBeans.class)
public abstract class ReconciliationIT {

    private static final AtomicInteger DAY = new AtomicInteger();

    @Autowired protected ClearingFileService files;
    @Autowired protected ReconciliationService reconciliation;
    @Autowired protected ClearingBatchRepository batches;
    @Autowired protected DiscrepancyRepository discrepancies;
    @Autowired protected ReconciliationRunRepository runs;
    @Autowired protected TestBeans.StubIssuerLedger issuer;
    @Autowired protected TestClock clock;

    protected LocalDate day;

    @BeforeEach
    void freshDay() {
        clock.set(TestBeans.BASE_TIME);
        // Un jour comptable différent par test : les journaux simulés ne se mélangent pas.
        day = LocalDate.of(2026, 1, 1).plusDays(DAY.incrementAndGet());
    }

    /** Envoie un fichier contenant ces lignes ; renvoie l'identifiant du lot. */
    protected UUID send(List<Row> rows) {
        UUID batchId = UUID.randomUUID();
        byte[] content = ClearingFixtures.bytes(ClearingFixtures.csv(rows));
        files.receive(ClearingFixtures.metadata(batchId, day, rows, content), content);
        return batchId;
    }

    protected void issuerHas(Row... rows) {
        for (Row r : rows) {
            issuer.add(day, r.asIssuerItem());
        }
    }

    protected List<Discrepancy> kinds(UUID batchId, DiscrepancyKind kind) {
        return discrepancies.findByBatchId(batchId).stream().filter(d -> d.getKind() == kind).toList();
    }
}
