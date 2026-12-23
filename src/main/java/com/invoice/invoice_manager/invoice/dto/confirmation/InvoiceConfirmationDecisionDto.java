package com.invoice.invoice_manager.invoice.dto.confirmation;

import com.invoice.invoice_manager.constants.InvoiceConfirmationAction;
import com.invoice.invoice_manager.constants.VendorResolutionAction;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.vendor.dto.VendorCreateRequestDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
public class    InvoiceConfirmationDecisionDto {

    @NotNull(message = "Extraction index is required")
    @Min(value = 0, message = "Extraction index cannot be negative")
    private Integer extractionIndex;

    @NotNull(message = "Confirmation action is required")
    private InvoiceConfirmationAction action;

    // Required for SAVE_AS_REVISION and CONFIRM_DUPLICATE
    private UUID targetInvoiceId;

    // Optional association with an existing vendor
    private UUID vendorId;

    private VendorResolutionAction vendorAction;

    @Valid
    private VendorCreateRequestDto vendorDetails;

    // Accountant-edited invoice data
    @Valid
    private ExtractedInvoiceDto invoice;

}