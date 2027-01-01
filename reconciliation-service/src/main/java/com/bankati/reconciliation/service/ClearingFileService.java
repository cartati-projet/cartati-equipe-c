package com.bankati.reconciliation.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.bankati.reconciliation.domain.ClearingBatch;
import com.bankati.reconciliation.domain.ClearingItem;
import com.bankati.reconciliation.domain.ItemType;
import com.bankati.reconciliation.dto.ClearingFileMetadata;
import com.bankati.reconciliation.dto.ClearingFileReceipt;
import com.bankati.reconciliation.exception.Errors;
import com.bankati.reconciliation.parse.ClearingCsvParser;
import com.bankati.reconciliation.parse.CsvFormatException;
import com.bankati.reconciliation.repository.ClearingBatchRepository;
import com.bankati.reconciliation.repository.ClearingItemRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

/**
 * Réception du fichier de compensation (contrat clearing-reconciliation).
 * Ordre des contrôles : empreinte SHA-256, puis idempotence sur batchId, puis lecture du CSV, puis cohérence avec les
 * métadonnées. Rien n'est enregistré tant qu'un contrôle échoue. La comparaison part APRÈS l'enregistrement validé.
 */
@Service
public class ClearingFileService {

    private static final Logger log = LoggerFactory.getLogger(ClearingFileService.class);

    private final ClearingBatchRepository batches;
    private final ClearingItemRepository items;
    private final ClearingCsvParser parser;
    private final ReconciliationService reconciliation;
    private final ObjectMapper mapper;
    private final Validator validator;
    private final TransactionTemplate tx;
    private final Clock clock;

    public ClearingFileService(ClearingBatchRepository batches, ClearingItemRepository items, ClearingCsvParser parser,
                               ReconciliationService reconciliation, ObjectMapper mapper, Validator validator,
                               PlatformTransactionManager txManager, Clock clock) {
        this.batches = batches;
        this.items = items;
        this.parser = parser;
        this.reconciliation = reconciliation;
        this.mapper = mapper.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .configure(DeserializationFeature.ACCEPT_FLOAT_AS_INT, false);
        this.validator = validator;
        this.tx = new TransactionTemplate(txManager);
        this.clock = clock;
    }

    /** Résultat : created=true pour un nouveau lot (HTTP 202), false pour un rejeu identique (HTTP 200). */
    public record Result(ClearingFileReceipt receipt, boolean created) {
    }

    public Result receive(String metadataJson, byte[] content) {
        ClearingFileMetadata metadata = readMetadata(metadataJson);
        if (!sha256(content).equals(metadata.sha256())) {
            throw Errors.checksumMismatch();
        }
        Optional<ClearingBatch> existing = batches.findById(metadata.batchId());
        if (existing.isPresent()) {
            return replay(existing.get(), metadata);
        }
        List<ClearingCsvParser.ParsedItem> parsed;
        try {
            parsed = parser.parse(content);
        } catch (CsvFormatException e) {
            throw Errors.validation("Fichier de compensation illisible : " + e.getMessage());
        }
        checkConsistency(metadata, parsed);

        try {
            ClearingBatch saved = tx.execute(status -> store(metadata, parsed));
            return new Result(ClearingFileReceipt.from(saved), true);
        } catch (DataIntegrityViolationException e) {
            // Deux envois simultanés du même lot : l'autre a gagné sur la clé primaire. On se comporte comme un rejeu.
            ClearingBatch winner = batches.findById(metadata.batchId())
                    .orElseThrow(() -> Errors.serviceUnavailable("Conflit transitoire, réessayez l'envoi"));
            return replay(winner, metadata);
        }
    }

    public ClearingFileReceipt status(UUID batchId) {
        return batches.findById(batchId).map(ClearingFileReceipt::from).orElseThrow(Errors::batchNotFound);
    }

    private Result replay(ClearingBatch existing, ClearingFileMetadata metadata) {
        if (!existing.getSha256().equals(metadata.sha256())) {
            throw Errors.batchConflict();
        }
        return new Result(ClearingFileReceipt.from(existing), false);
    }

    private ClearingBatch store(ClearingFileMetadata m, List<ClearingCsvParser.ParsedItem> parsed) {
        ClearingBatch batch = batches.saveAndFlush(new ClearingBatch(m.batchId(), m.businessDate(), m.itemCount(),
                m.captureTotalCents(), m.refundTotalCents(), m.sha256(), m.generatedAt(), clock.instant()));
        List<ClearingItem> entities = new ArrayList<>(parsed.size());
        for (ClearingCsvParser.ParsedItem p : parsed) {
            entities.add(new ClearingItem(m.batchId(), p.lineNo(), p.transactionId(), p.authorizationCode(), p.type(),
                    p.amountCents(), p.currency(), p.cardMasked(), p.merchantId(), p.status(), p.occurredAt()));
        }
        items.saveAll(entities);
        // Le lancement n'a lieu qu'une fois le lot validé en base, jamais avant.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    reconciliation.submit(m.batchId());
                }
            });
        }
        log.info("Lot {} reçu pour le jour {} : {} lignes", m.batchId(), m.businessDate(), parsed.size());
        return batch;
    }

    private ClearingFileMetadata readMetadata(String json) {
        if (json == null || json.isBlank()) {
            throw Errors.validation("La partie « metadata » est obligatoire");
        }
        ClearingFileMetadata metadata;
        try {
            metadata = mapper.readValue(json, ClearingFileMetadata.class);
        } catch (JsonProcessingException e) {
            throw Errors.validation("Métadonnées illisibles ou invalides");
        }
        Set<ConstraintViolation<ClearingFileMetadata>> violations = validator.validate(metadata);
        if (!violations.isEmpty()) {
            String fields = violations.stream().map(v -> v.getPropertyPath().toString()).sorted()
                    .reduce((a, b) -> a + ", " + b).orElse("");
            throw Errors.validation("Métadonnées invalides : " + fields);
        }
        return metadata;
    }

    private static void checkConsistency(ClearingFileMetadata m, List<ClearingCsvParser.ParsedItem> parsed) {
        long captures = parsed.stream().filter(p -> p.type() == ItemType.CAPTURE).mapToLong(p -> p.amountCents()).sum();
        long refunds = parsed.stream().filter(p -> p.type() == ItemType.REFUND).mapToLong(p -> p.amountCents()).sum();
        if (parsed.size() != m.itemCount()) {
            throw Errors.validation("itemCount (" + m.itemCount() + ") ne correspond pas au nombre de lignes ("
                    + parsed.size() + ")");
        }
        if (captures != m.captureTotalCents()) {
            throw Errors.validation("captureTotalCents ne correspond pas à la somme des captures du fichier");
        }
        if (refunds != m.refundTotalCents()) {
            throw Errors.validation("refundTotalCents ne correspond pas à la somme des remboursements du fichier");
        }
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
