package com.invoice.invoice_manager.invoice.service;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.invoice.invoice_manager.constants.DuplicateStatus;
import com.invoice.invoice_manager.constants.PaymentStatus;
import com.invoice.invoice_manager.constants.ProcessingStatus;
import com.invoice.invoice_manager.constants.ReviewStatus;

import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedLineItemDto;
import com.invoice.invoice_manager.invoice.entity.Invoice;
import com.invoice.invoice_manager.invoice.entity.InvoiceLineItem;
import com.invoice.invoice_manager.invoice.entity.UploadedDocument;
import com.invoice.invoice_manager.invoice.repository.InvoiceRepository;
import com.invoice.invoice_manager.invoice.util.InvoiceNumberUtil;
import com.invoice.invoice_manager.user.entity.User;
import com.invoice.invoice_manager.vendor.entity.Vendor;
import com.invoice.invoice_manager.vendor.repository.VendorRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InvoicePersistenceService {

    private final InvoiceRepository invoiceRepository;
    private final VendorRepository vendorRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public Invoice persistInvoice(
            ExtractedInvoiceDto extracted,
            UploadedDocument document,
            User uploadedBy,
            Invoice revisedFrom,
            boolean potentialDuplicate) {

        Invoice invoice = new Invoice();

        // Associate source document
        invoice.setSourceDocument(document);

        invoice.setSourcePageStart(extracted.getSourcePageStart());
        invoice.setSourcePageEnd(extracted.getSourcePageEnd());

        // Invoice details
        invoice.setVendorNameOnInvoice(extracted.getVendorName());
        invoice.setGstinOnInvoice(extracted.getGstin());
        invoice.setInvoiceNumber(extracted.getInvoiceNumber());

        invoice.setNormalizedInvoiceNumber(
                InvoiceNumberUtil.normalize(
                        extracted.getInvoiceNumber()
                )
        );

        invoice.setInvoiceDate(extracted.getInvoiceDate());
        invoice.setDueDate(extracted.getDueDate());
        invoice.setCurrency(extracted.getCurrency());

        invoice.setSubtotal(extracted.getSubtotal());
        invoice.setTaxAmount(extracted.getTaxAmount());
        invoice.setTotalAmount(extracted.getTotalAmount());

        // User and processing information
        invoice.setUploadedBy(uploadedBy);
        invoice.setPaymentStatus(PaymentStatus.UNPAID);
        invoice.setProcessingStatus(ProcessingStatus.COMPLETED);
        invoice.setReviewStatus(ReviewStatus.NEEDS_REVIEW);

        invoice.setDuplicateStatus(
                potentialDuplicate
                        ? DuplicateStatus.DISMISSED
                        : DuplicateStatus.NONE
        );

        // Link revised invoice to its previous version
        if (revisedFrom != null) {
            invoice.setRevisedFromInvoice(revisedFrom);
        }

        // Preserve original Gemini extraction for audit/debugging
        invoice.setAiExtractedData(
                objectMapper.valueToTree(extracted)
        );

        // Associate vendor only when GSTIN matches exactly
        associateVendor(invoice);

        // Add line items
        int lineNumber = 1;

        if (extracted.getLineItems() != null) {

            for (ExtractedLineItemDto extractedItem :
                    extracted.getLineItems()) {

                InvoiceLineItem item = new InvoiceLineItem();

                item.setLineNumber(lineNumber++);
                item.setDescription(extractedItem.getDescription());
                item.setQuantity(extractedItem.getQuantity());
                item.setUnitPrice(extractedItem.getUnitPrice());
                item.setTotal(extractedItem.getTotal());

                invoice.addLineItem(item);
            }
        }

        return invoiceRepository.save(invoice);
    }

    private void associateVendor(Invoice invoice) {

        String name = invoice.getVendorNameOnInvoice().replace(" ","");
        name = name.replace(".","");

        vendorRepository.findVendorByRegisteredNameEqualsIgnoreCase(name)
                .ifPresent(invoice::setVendor);
    }
}
