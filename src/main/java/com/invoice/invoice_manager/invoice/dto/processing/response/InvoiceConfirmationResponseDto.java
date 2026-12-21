package com.invoice.invoice_manager.invoice.dto.processing.response;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public class InvoiceConfirmationResponseDto {

    private UUID documentId;

    private String message;

    private List<UUID> savedInvoiceIds;

    private int confirmedDuplicateCount;

    private int skippedCount;
}