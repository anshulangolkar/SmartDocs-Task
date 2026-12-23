package com.invoice.invoice_manager.invoice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.invoice.dto.extraction.InvoiceExtractionResponseDto;
import com.invoice.invoice_manager.invoice.dto.processing.response.ExistingInvoiceSummaryDto;
import com.invoice.invoice_manager.invoice.entity.Invoice;
import com.invoice.invoice_manager.invoice.entity.UploadedDocument;
import com.invoice.invoice_manager.invoice.repository.InvoiceRepository;
import com.invoice.invoice_manager.invoice.repository.UploadedDocumentRepository;
import com.invoice.invoice_manager.invoice.util.InvoiceNumberUtil;

import com.invoice.invoice_manager.invoice.util.VendorNameUtil;
import lombok.RequiredArgsConstructor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;


@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceDuplicateDetectionService {

    private final InvoiceRepository invoiceRepository;
    private final UploadedDocumentRepository uploadedDocumentRepository;
    private final ObjectMapper objectMapper;

    public List<ExistingInvoiceSummaryDto> findPotentialDuplicates(
            UUID currentDocumentId,
            ExtractedInvoiceDto extractedInvoice) {

        String normalizedInvoiceNumber =
                InvoiceNumberUtil.normalize(
                        extractedInvoice.getInvoiceNumber()
                );

        String normalizedVendorName =
                VendorNameUtil.normalize(
                        extractedInvoice.getVendorName()
                );

        // Cannot reliably detect duplicates without both values.
        if (normalizedInvoiceNumber == null ||
                normalizedVendorName == null) {

            return List.of();
        }

        List<ExistingInvoiceSummaryDto> duplicateCandidates =
                new ArrayList<>();

        // 1. Search already-confirmed invoices.
        List<Invoice> existingInvoices =
                invoiceRepository.findByNormalizedInvoiceNumber(
                        normalizedInvoiceNumber
                );

        for (Invoice invoice : existingInvoices) {

            String existingVendorName =
                    VendorNameUtil.normalize(
                            invoice.getVendorNameOnInvoice()
                    );

            if (normalizedVendorName.equals(existingVendorName)) {

                duplicateCandidates.add(
                        toConfirmedInvoiceSummary(invoice)
                );
            }
        }

        // 2. Search previously extracted, unconfirmed invoices.
        List<UploadedDocument> existingDocuments =
                uploadedDocumentRepository
                        .findDocumentsWithMatchingInvoiceNumber(
                                currentDocumentId,
                                normalizedInvoiceNumber
                        );

        for (UploadedDocument document : existingDocuments) {

            try {

                InvoiceExtractionResponseDto extractionResponse =
                        objectMapper.treeToValue(
                                document.getExtractionData(),
                                InvoiceExtractionResponseDto.class
                        );

                if (extractionResponse == null ||
                        extractionResponse.getInvoices() == null) {
                    continue;
                }

                List<ExtractedInvoiceDto> previousInvoices =
                        extractionResponse.getInvoices();

                for (int index = 0;
                     index < previousInvoices.size();
                     index++) {

                    ExtractedInvoiceDto previousInvoice =
                            previousInvoices.get(index);

                    String previousVendorName =
                            VendorNameUtil.normalize(
                                    previousInvoice.getVendorName()
                            );

                    String previousInvoiceNumber =
                            InvoiceNumberUtil.normalize(
                                    previousInvoice.getInvoiceNumber()
                            );

                    // Verify both vendor name and invoice number.
                    if (normalizedVendorName.equals(previousVendorName)
                            && normalizedInvoiceNumber.equals(
                            previousInvoiceNumber)) {

                        duplicateCandidates.add(
                                toPendingExtractionSummary(
                                        document,
                                        index,
                                        previousInvoice
                                )
                        );
                    }
                }

            } catch (JsonProcessingException exception) {

                // A malformed historical extraction should not prevent
                // the current document from being processed.
                log.warn(
                        "Could not read extraction data for document {}",
                        document.getId(),
                        exception
                );
            }
        }

        return duplicateCandidates;
    }

    private ExistingInvoiceSummaryDto toConfirmedInvoiceSummary(
            Invoice invoice) {

        return ExistingInvoiceSummaryDto.builder()
                .invoiceId(invoice.getId())
                .sourceDocumentId(
                        invoice.getSourceDocument() != null
                                ? invoice.getSourceDocument().getId()
                                : null
                )
                .sourceFileName(
                        invoice.getSourceDocument() != null
                                ? invoice.getSourceDocument()
                                  .getOriginalFileName()
                                : null
                )
                .sourceType("CONFIRMED_INVOICE")
                .vendorName(invoice.getVendorNameOnInvoice())
                .gstin(invoice.getGstinOnInvoice())
                .invoiceNumber(invoice.getInvoiceNumber())
                .invoiceDate(invoice.getInvoiceDate())
                .subtotal(invoice.getSubtotal())
                .taxAmount(invoice.getTaxAmount())
                .totalAmount(invoice.getTotalAmount())
                .currency(invoice.getCurrency())
                .paymentStatus(
                        invoice.getPaymentStatus() != null
                                ? invoice.getPaymentStatus().name()
                                : null
                )
                .reviewStatus(
                        invoice.getReviewStatus() != null
                                ? invoice.getReviewStatus().name()
                                : null
                )
                .build();
    }

    private ExistingInvoiceSummaryDto toPendingExtractionSummary(
            UploadedDocument document,
            int extractionIndex,
            ExtractedInvoiceDto invoice) {

        return ExistingInvoiceSummaryDto.builder()
                .invoiceId(null)
                .sourceDocumentId(document.getId())
                .sourceFileName(document.getOriginalFileName())
                .extractionIndex(extractionIndex)
                .sourceType("PENDING_EXTRACTION")
                .vendorName(invoice.getVendorName())
                .gstin(invoice.getGstin())
                .invoiceNumber(invoice.getInvoiceNumber())
                .invoiceDate(invoice.getInvoiceDate())
                .subtotal(invoice.getSubtotal())
                .taxAmount(invoice.getTaxAmount())
                .totalAmount(invoice.getTotalAmount())
                .currency(invoice.getCurrency())
                .paymentStatus(null)
                .reviewStatus(null)
                .build();
    }
}
