package com.invoice.invoice_manager.invoice.dto.confirmation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class InvoiceConfirmationRequestDto {

    @NotEmpty(message = "At least one invoice decision is required")
    @Valid
    private List<InvoiceConfirmationDecisionDto> decisions =
            new ArrayList<>();
}
