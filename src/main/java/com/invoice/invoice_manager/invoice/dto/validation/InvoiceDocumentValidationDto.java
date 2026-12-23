package com.invoice.invoice_manager.invoice.dto.validation;


import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class InvoiceDocumentValidationDto {

    private int totalInvoicesValidated;

    private int totalErrors;

    private int totalWarnings;

    @Builder.Default
    private List<InvoiceValidationResultDto> invoiceResults =
            new ArrayList<>();
}
