package com.invoice.invoice_manager.invoice.dto.processing.response;

import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class InvoiceDecisionDto {

    private Integer extractionIndex;

    private Decision decision;

    private UUID existingInvoiceId;

    public enum Decision {

        SAVE_NEW,

        SAVE_AS_REVISION,

        CONFIRM_DUPLICATE,

        SKIP
    }
}