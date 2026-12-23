package com.invoice.invoice_manager.invoice.dto.processing.response;

import com.invoice.invoice_manager.constants.ReviewStatus;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.invoice.dto.validation.InvoiceValidationResultDto;
import com.invoice.invoice_manager.vendor.dto.VendorMatchDto;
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

    private ReviewStatus reviewStatus;

    private InvoiceValidationResultDto validationResult;

    private VendorMatchDto vendorMatch;

}