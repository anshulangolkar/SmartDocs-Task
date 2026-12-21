package com.invoice.invoice_manager.invoice.dto.processing.response;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class InvoiceConfirmationRequestDto {

    private List<InvoiceDecisionDto> decisions;
}