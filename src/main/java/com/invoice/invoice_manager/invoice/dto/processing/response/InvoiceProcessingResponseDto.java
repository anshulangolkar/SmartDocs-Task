package com.invoice.invoice_manager.invoice.dto.processing.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public class InvoiceProcessingResponseDto {

    private UUID documentId;

    private String message;

    private int totalInvoicesExtracted;

    private List<InvoiceReviewDto> invoices;
}
