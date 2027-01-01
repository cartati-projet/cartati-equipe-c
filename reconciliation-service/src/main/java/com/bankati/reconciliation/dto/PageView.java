package com.bankati.reconciliation.dto;

import java.util.List;

import org.springframework.data.domain.Page;

public record PageView<T>(List<T> items, int page, int size, long totalItems) {

    public static <T> PageView<T> of(Page<T> page) {
        return new PageView<>(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements());
    }
}
