package com.invoice.invoice_manager.invoice.dto.extraction;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
public class ExtractedLineItemDto {

    private String description;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal total;
}