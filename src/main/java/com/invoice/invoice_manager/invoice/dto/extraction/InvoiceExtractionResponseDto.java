package com.invoice.invoice_manager.invoice.dto.extraction;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class InvoiceExtractionResponseDto {

    private List<ExtractedInvoiceDto> invoices = new ArrayList<>();

}
