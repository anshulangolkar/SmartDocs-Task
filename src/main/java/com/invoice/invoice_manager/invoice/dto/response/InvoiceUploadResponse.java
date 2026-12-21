package com.invoice.invoice_manager.invoice.dto.response;

import com.invoice.invoice_manager.invoice.dto.processing.response.InvoiceProcessingResponseDto;
import com.invoice.invoice_manager.invoice.dto.processing.response.InvoiceReviewDto;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class InvoiceUploadResponse {

    private UUID batchId;
    private String message;
    private Integer totalFiles;
    private List<InvoiceProcessingResponseDto> documents;
    private Integer totalInvoicesExtracted;
    private List<InvoiceReviewDto> invoices;

}
