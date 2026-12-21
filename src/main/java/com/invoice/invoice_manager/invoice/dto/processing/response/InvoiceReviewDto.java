package com.invoice.invoice_manager.invoice.dto.processing.response;

import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
@AllArgsConstructor
public class InvoiceReviewDto {

    private int extractionIndex;

    private ExtractedInvoiceDto newInvoice;

    private boolean potentialDuplicate;

    private List<ExistingInvoiceSummaryDto> existingInvoices;
}