package com.invoice.invoice_manager.invoice.dto.confirmation;

import com.invoice.invoice_manager.constants.InvoiceConfirmationAction;
import lombok.*;

import java.util.UUID;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceConfirmationResultDto {

    private Integer extractionIndex;

    private InvoiceConfirmationAction action;

    private UUID invoiceId;

    private UUID targetInvoiceId;

    private String invoiceNumber;

    private String message;
}