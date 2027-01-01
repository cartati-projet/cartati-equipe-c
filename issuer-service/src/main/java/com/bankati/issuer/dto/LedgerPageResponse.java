package com.bankati.issuer.dto;

import java.time.LocalDate;
import java.util.List;

public record LedgerPageResponse(LocalDate businessDate, int page, int size, long totalItems,
                                 long captureTotalCents, long refundTotalCents, List<LedgerItem> items) {
}
