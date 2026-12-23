package com.invoice.invoice_manager.invoice.controller;

import com.invoice.invoice_manager.invoice.dto.confirmation.InvoiceConfirmationRequestDto;
import com.invoice.invoice_manager.invoice.dto.confirmation.InvoiceConfirmationResponseDto;
import com.invoice.invoice_manager.invoice.service.InvoiceConfirmationService;
import com.invoice.invoice_manager.user.entity.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
public class InvoiceConfirmationController {

    private final InvoiceConfirmationService invoiceConfirmationService;

    @PostMapping(
            value = "/documents/{documentId}/confirm",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<InvoiceConfirmationResponseDto> confirmInvoices(
            @PathVariable UUID documentId,
            @Valid @RequestBody InvoiceConfirmationRequestDto request,
            Authentication authentication) {

        User currentUser = (User) authentication.getPrincipal();

        assert currentUser != null;
        InvoiceConfirmationResponseDto response =
                invoiceConfirmationService.confirmInvoices(
                        documentId,
                        request,
                        currentUser
                );

        return ResponseEntity.ok(response);
    }
}