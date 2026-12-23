package com.invoice.invoice_manager.invoice.controller;

import com.invoice.invoice_manager.invoice.dto.response.InvoiceUploadResponse;
import com.invoice.invoice_manager.invoice.service.InvoiceUploadService;
import com.invoice.invoice_manager.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
public class InvoiceUploadController {

    private final InvoiceUploadService invoiceUploadService;

    @PostMapping(
            value = "/upload",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<InvoiceUploadResponse> uploadInvoices(
            @RequestParam("files") List<MultipartFile> files,
            Authentication authentication) {

        User uploadedBy = (User) authentication.getPrincipal();

        InvoiceUploadResponse response =
                invoiceUploadService.uploadInvoices(
                        files,
                        uploadedBy
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}