package com.invoice.invoice_manager.invoice.dto.processing.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public class ExistingInvoiceSummaryDto {

    private UUID invoiceId;

    private String vendorName;

    private String gstin;

    private String invoiceNumber;

    private LocalDate invoiceDate;

    private BigDecimal subtotal;

    private BigDecimal taxAmount;

    private BigDecimal totalAmount;

    private String currency;

    private String paymentStatus;

    private String reviewStatus;
}