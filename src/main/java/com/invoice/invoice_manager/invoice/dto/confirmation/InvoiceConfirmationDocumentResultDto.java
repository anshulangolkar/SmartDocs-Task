package com.invoice.invoice_manager.invoice.dto.confirmation;

import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceConfirmationDocumentResultDto {

    private Instant confirmedAt;

    private UUID confirmedBy;

    private int totalDecisions;

    private int totalInvoicesSaved;

    private int totalRevisionsSaved;

    private int totalDuplicatesConfirmed;

    private int totalInvoicesSkipped;

    private List<InvoiceConfirmationResultDto> results;
}
