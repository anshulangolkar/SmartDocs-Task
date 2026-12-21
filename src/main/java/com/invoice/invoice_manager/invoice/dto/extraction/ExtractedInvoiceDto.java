package com.invoice.invoice_manager.invoice.dto.extraction;


import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class ExtractedInvoiceDto {

    private String vendorName;

    private String gstin;

    private String invoiceNumber;

    private LocalDate invoiceDate;

    private LocalDate dueDate;

    private String currency;

    private BigDecimal subtotal;

    private BigDecimal taxAmount;

    private BigDecimal totalAmount;

    private Integer sourcePageStart;

    private Integer sourcePageEnd;

    private List<ExtractedLineItemDto> lineItems = new ArrayList<>();
}