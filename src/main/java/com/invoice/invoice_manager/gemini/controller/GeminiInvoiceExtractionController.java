package com.invoice.invoice_manager.gemini.controller;

import com.invoice.invoice_manager.gemini.service.GeminiInvoiceExtractionService;
import com.invoice.invoice_manager.invoice.dto.extraction.InvoiceExtractionResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/gemini")
@RequiredArgsConstructor
public class GeminiInvoiceExtractionController {

    private final GeminiInvoiceExtractionService geminiInvoiceExtractionService;

/*    @PostMapping(
            value = "/extract-invoice",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<InvoiceExtractionResponseDto> geminiInvoiceExtraction(
            @RequestParam("file") MultipartFile pdfFile) throws IOException {

        InvoiceExtractionResponseDto response =
                geminiInvoiceExtractionService.extractInvoices(pdfFile);

        return ResponseEntity.ok(response);
    }*/


}
