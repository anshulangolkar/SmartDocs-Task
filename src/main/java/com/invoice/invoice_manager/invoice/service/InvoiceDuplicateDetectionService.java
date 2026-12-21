package com.invoice.invoice_manager.invoice.service;

import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.invoice.dto.processing.response.ExistingInvoiceSummaryDto;
import com.invoice.invoice_manager.invoice.entity.Invoice;
import com.invoice.invoice_manager.invoice.repository.InvoiceRepository;
import com.invoice.invoice_manager.invoice.util.InvoiceNumberUtil;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InvoiceDuplicateDetectionService {

    private final InvoiceRepository invoiceRepository;

    public List<ExistingInvoiceSummaryDto> findPotentialDuplicates(
            ExtractedInvoiceDto extractedInvoice) {

        String normalizedNumber =
                InvoiceNumberUtil.normalize(
                        extractedInvoice.getInvoiceNumber()
                );

        if (normalizedNumber == null) {
            return List.of();
        }

        List<Invoice> matches;

        String gstin = extractedInvoice.getGstin();

        if (gstin != null && !gstin.isBlank()) {

            matches = invoiceRepository.findByGstinAndInvoiceNumber(
                    gstin.trim(),
                    normalizedNumber
            );

        } else {

            String vendorName = extractedInvoice.getVendorName();

            if (vendorName == null || vendorName.isBlank()) {
                return List.of();
            }

            matches = invoiceRepository.findByVendorNameAndInvoiceNumber(
                    vendorName.trim(),
                    normalizedNumber
            );
        }

        return matches.stream()
                .map(this::toSummaryDto)
                .toList();
    }

    private ExistingInvoiceSummaryDto toSummaryDto(Invoice invoice) {

        return ExistingInvoiceSummaryDto.builder()
                .invoiceId(invoice.getId())
                .vendorName(invoice.getVendorNameOnInvoice())
                .gstin(invoice.getGstinOnInvoice())
                .invoiceNumber(invoice.getInvoiceNumber())
                .invoiceDate(invoice.getInvoiceDate())
                .subtotal(invoice.getSubtotal())
                .taxAmount(invoice.getTaxAmount())
                .totalAmount(invoice.getTotalAmount())
                .currency(invoice.getCurrency())
                .paymentStatus(invoice.getPaymentStatus().name())
                .reviewStatus(invoice.getReviewStatus().name())
                .build();
    }
}
