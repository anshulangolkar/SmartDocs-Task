package com.invoice.invoice_manager.invoice.dto.processing.response;

import com.invoice.invoice_manager.constants.ProcessingStatus;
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
    private String fileName;
    private ProcessingStatus processingStatus;
    private String message;

    private int totalInvoicesExtracted;

    @Builder.Default
    private List<InvoiceReviewDto> invoices = List.of();
}