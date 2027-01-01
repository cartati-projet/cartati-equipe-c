package com.bankati.reconciliation.web;

import java.io.IOException;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bankati.reconciliation.dto.ClearingFileReceipt;
import com.bankati.reconciliation.exception.Errors;
import com.bankati.reconciliation.service.ClearingFileService;

import io.swagger.v3.oas.annotations.Hidden;

/**
 * Contrat clearing-reconciliation (équipe B vers nous). Jamais routé par la gateway ; protégé par X-Internal-Token
 * (InternalTokenFilter).
 */
@RestController
@RequestMapping("/internal/clearing-files")
@Hidden
public class InternalClearingController {

    private final ClearingFileService files;

    public InternalClearingController(ClearingFileService files) {
        this.files = files;
    }

    /** 202 pour un nouveau lot, 200 pour un rejeu identique, 409 BATCH_CONFLICT, 400 CHECKSUM_MISMATCH. */
    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<ClearingFileReceipt> receive(@RequestPart("metadata") String metadata,
                                                       @RequestPart("file") MultipartFile file) {
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw Errors.validation("Fichier illisible");
        }
        ClearingFileService.Result result = files.receive(metadata, content);
        return ResponseEntity.status(result.created() ? HttpStatus.ACCEPTED : HttpStatus.OK).body(result.receipt());
    }

    @GetMapping("/{batchId}")
    public ClearingFileReceipt status(@PathVariable UUID batchId) {
        return files.status(batchId);
    }
}
