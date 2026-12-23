package com.invoice.invoice_manager.invoice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoice.invoice_manager.constants.*;
import com.invoice.invoice_manager.exception.AccessDeniedException;
import com.invoice.invoice_manager.exception.InvoiceNotFoundException;
import com.invoice.invoice_manager.invoice.dto.confirmation.*;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedLineItemDto;
import com.invoice.invoice_manager.invoice.dto.extraction.InvoiceExtractionResponseDto;
import com.invoice.invoice_manager.invoice.dto.validation.InvoiceValidationResultDto;
import com.invoice.invoice_manager.invoice.entity.Invoice;
import com.invoice.invoice_manager.invoice.entity.InvoiceLineItem;
import com.invoice.invoice_manager.invoice.entity.UploadedDocument;
import com.invoice.invoice_manager.invoice.repository.InvoiceRepository;
import com.invoice.invoice_manager.invoice.repository.UploadedDocumentRepository;
import com.invoice.invoice_manager.invoice.util.InvoiceNumberUtil;
import com.invoice.invoice_manager.user.entity.User;
import com.invoice.invoice_manager.vendor.dto.VendorCreateRequestDto;
import com.invoice.invoice_manager.vendor.entity.Vendor;
import com.invoice.invoice_manager.vendor.repository.VendorRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceConfirmationService {

    private final UploadedDocumentRepository uploadedDocumentRepository;
    private final InvoiceRepository invoiceRepository;
    private final VendorRepository vendorRepository;
    private final InvoiceValidationService invoiceValidationService;
    private final ObjectMapper objectMapper;

    @Transactional
    public InvoiceConfirmationResponseDto confirmInvoices(
            UUID documentId,
            InvoiceConfirmationRequestDto request,
            User currentUser) {

        // 1. Lock the document to prevent concurrent confirmation.
        UploadedDocument document = uploadedDocumentRepository
                .findByIdWithBatchAndUploaderForUpdate(documentId)
                .orElseThrow(() ->
                        new EntityNotFoundException(
                                "Uploaded document not found: " + documentId
                        )
                );

        // 2. Verify document ownership.
        UUID ownerId = document.getBatch().getUploadedBy().getId();

        if (!ownerId.equals(currentUser.getId())) {
            throw new AccessDeniedException(
                    "You are not authorized to confirm this document"
            );
        }

        // 3. Only documents awaiting confirmation can be confirmed.
        if (document.getProcessingStatus()
                != ProcessingStatus.AWAITING_CONFIRMATION) {

            throw new IllegalStateException(
                    "Document cannot be confirmed. Current status: "
                            + document.getProcessingStatus()
            );
        }

        // 4. Read the original Gemini extraction.
        InvoiceExtractionResponseDto extractionResponse;

        try {
            extractionResponse = objectMapper.treeToValue(
                    document.getExtractionData(),
                    InvoiceExtractionResponseDto.class
            );
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "Could not read the saved invoice extraction data",
                    exception
            );
        }

        if (extractionResponse == null
                || extractionResponse.getInvoices() == null
                || extractionResponse.getInvoices().isEmpty()) {

            throw new IllegalStateException(
                    "No extracted invoices are available for confirmation"
            );
        }

        List<ExtractedInvoiceDto> extractedInvoices =
                extractionResponse.getInvoices();

        List<InvoiceConfirmationDecisionDto> decisions =
                request.getDecisions();

        validateDecisionIndexes(decisions, extractedInvoices.size());

        // 5. Process each accountant decision.
        List<InvoiceConfirmationResultDto> results = new ArrayList<>();

        int totalInvoicesSaved = 0;
        int totalRevisionsSaved = 0;
        int totalDuplicatesConfirmed = 0;
        int totalInvoicesSkipped = 0;

        for (InvoiceConfirmationDecisionDto decision : decisions) {

            int extractionIndex = decision.getExtractionIndex();

            ExtractedInvoiceDto originalExtraction =
                    extractedInvoices.get(extractionIndex);

            switch (decision.getAction()) {

                case SAVE_NEW -> {

                    validateTargetInvoiceIsAbsent(decision);

                    Invoice invoice = saveInvoice(
                            document,
                            originalExtraction,
                            decision,
                            extractionIndex,
                            currentUser
                    );

                    results.add(
                            buildResult(
                                    decision,
                                    invoice.getId(),
                                    null,
                                    invoice.getInvoiceNumber(),
                                    "Invoice saved successfully"
                            )
                    );

                    totalInvoicesSaved++;
                }

                case SAVE_AS_REVISION -> {

                    validateTargetInvoiceIsPresent(decision);

                    Invoice originalInvoice = invoiceRepository
                            .findById(decision.getTargetInvoiceId())
                            .orElseThrow(() ->
                                    new EntityNotFoundException(
                                            "Original invoice not found: "
                                                    + decision.getTargetInvoiceId()
                                    )
                            );

                    Invoice revisedInvoice = saveInvoice(
                            document,
                            originalExtraction,
                            decision,
                            extractionIndex,
                            currentUser
                    );

                    revisedInvoice.setRevisedFromInvoice(originalInvoice);

                    invoiceRepository.save(revisedInvoice);

                    results.add(
                            buildResult(
                                    decision,
                                    revisedInvoice.getId(),
                                    originalInvoice.getId(),
                                    revisedInvoice.getInvoiceNumber(),
                                    "Revised invoice saved successfully"
                            )
                    );

                    totalRevisionsSaved++;
                }

                case CONFIRM_DUPLICATE -> {

                    validateTargetInvoiceIsPresent(decision);

                    Invoice targetInvoice = invoiceRepository
                            .findById(decision.getTargetInvoiceId())
                            .orElseThrow(() ->
                                    new InvoiceNotFoundException(
                                            "Target invoice not found: "
                                                    + decision.getTargetInvoiceId()
                                    )
                            );

                    results.add(
                            buildResult(
                                    decision,
                                    null,
                                    targetInvoice.getId(),
                                    originalExtraction.getInvoiceNumber(),
                                    "Confirmed as duplicate of invoice "
                                            + targetInvoice.getInvoiceNumber()
                            )
                    );

                    totalDuplicatesConfirmed++;
                }

                case SKIP -> {

                    validateTargetInvoiceIsAbsent(decision);

                    results.add(
                            buildResult(
                                    decision,
                                    null,
                                    null,
                                    originalExtraction.getInvoiceNumber(),
                                    "Invoice skipped by accountant"
                            )
                    );

                    totalInvoicesSkipped++;
                }
            }
        }

        // 6. Build the audit record.
        InvoiceConfirmationDocumentResultDto confirmationResults =
                InvoiceConfirmationDocumentResultDto.builder()
                        .confirmedAt(Instant.now())
                        .confirmedBy(currentUser.getId())
                        .totalDecisions(decisions.size())
                        .totalInvoicesSaved(totalInvoicesSaved)
                        .totalRevisionsSaved(totalRevisionsSaved)
                        .totalDuplicatesConfirmed(totalDuplicatesConfirmed)
                        .totalInvoicesSkipped(totalInvoicesSkipped)
                        .results(results)
                        .build();

        // 7. Persist the accountant's confirmation decisions.
        document.setConfirmationResults(
                objectMapper.valueToTree(confirmationResults)
        );

        // 8. Mark document confirmation as completed.
        document.setProcessingStatus(ProcessingStatus.COMPLETED);

        uploadedDocumentRepository.save(document);

        log.info(
                "Document {} confirmed by user {}. Saved: {}, Revisions: {}, "
                        + "Duplicates: {}, Skipped: {}",
                documentId,
                currentUser.getId(),
                totalInvoicesSaved,
                totalRevisionsSaved,
                totalDuplicatesConfirmed,
                totalInvoicesSkipped
        );

        return InvoiceConfirmationResponseDto.builder()
                .documentId(documentId)
                .message("Invoice confirmation completed successfully")
                .totalDecisions(decisions.size())
                .totalInvoicesSaved(totalInvoicesSaved)
                .totalRevisionsSaved(totalRevisionsSaved)
                .totalDuplicatesConfirmed(totalDuplicatesConfirmed)
                .totalInvoicesSkipped(totalInvoicesSkipped)
                .results(results)
                .build();
    }

    private Invoice saveInvoice(
            UploadedDocument document,
            ExtractedInvoiceDto originalExtraction,
            InvoiceConfirmationDecisionDto decision,
            int extractionIndex,
            User currentUser) {

        ExtractedInvoiceDto confirmedInvoice = decision.getInvoice();

        if (confirmedInvoice == null) {
            throw new IllegalArgumentException(
                    "Invoice details are required for saving an invoice"
            );
        }

        // 1. Validate accountant-edited invoice data.
        InvoiceValidationResultDto validationResult =
                invoiceValidationService.validate(
                        confirmedInvoice,
                        false
                );

        if (!validationResult.isValid()) {
            throw new IllegalArgumentException(
                    "Invoice contains validation errors and cannot be saved: "
                            + validationResult.getIssues()
            );
        }

        // 2. Resolve the vendor based on the accountant's explicit choice.
        Vendor vendor = resolveVendor(decision, confirmedInvoice);

        // 3. Create invoice.
        Invoice invoice = new Invoice();

        invoice.setSourceDocument(document);
        invoice.setExtractionIndex(extractionIndex);
        invoice.setUploadedBy(currentUser);
        invoice.setReviewedBy(currentUser);

        invoice.setVendor(vendor);

        // Preserve invoice-specific vendor details.
        invoice.setVendorNameOnInvoice(
                confirmedInvoice.getVendorName()
        );

        invoice.setGstinOnInvoice(
                confirmedInvoice.getGstin()
        );

        invoice.setInvoiceNumber(
                confirmedInvoice.getInvoiceNumber().trim()
        );

        invoice.setNormalizedInvoiceNumber(
                InvoiceNumberUtil.normalize(
                        confirmedInvoice.getInvoiceNumber()
                )
        );

        invoice.setInvoiceDate(confirmedInvoice.getInvoiceDate());
        invoice.setDueDate(confirmedInvoice.getDueDate());

        invoice.setCurrency(
                confirmedInvoice.getCurrency()
                        .trim()
                        .toUpperCase(Locale.ROOT)
        );

        invoice.setSubtotal(confirmedInvoice.getSubtotal());
        invoice.setTaxAmount(confirmedInvoice.getTaxAmount());
        invoice.setTotalAmount(confirmedInvoice.getTotalAmount());

        invoice.setSourcePageStart(
                confirmedInvoice.getSourcePageStart()
        );

        invoice.setSourcePageEnd(
                confirmedInvoice.getSourcePageEnd()
        );

        // Preserve original Gemini extraction JSON.
        JsonNode originalExtractionJson =
                document.getExtractionData()
                        .path("invoices")
                        .get(extractionIndex);

        invoice.setAiExtractedData(originalExtractionJson);

        // Store validation results for accountant-edited values.
        invoice.setValidationResults(
                objectMapper.valueToTree(validationResult)
        );

        invoice.setProcessingStatus(ProcessingStatus.COMPLETED);
        invoice.setReviewStatus(ReviewStatus.REVIEWED);
        invoice.setDuplicateStatus(DuplicateStatus.NONE);
        invoice.setPaymentStatus(PaymentStatus.UNPAID);

        invoice.setExtractionCompletedAt(Instant.now());
        invoice.setReviewedAt(Instant.now());

        // 4. Create line items.
        List<ExtractedLineItemDto> extractedLineItems =
                confirmedInvoice.getLineItems();

        if (extractedLineItems != null) {

            int lineNumber = 1;

            for (ExtractedLineItemDto extractedLineItem : extractedLineItems) {

                InvoiceLineItem lineItem = new InvoiceLineItem();

                lineItem.setLineNumber(lineNumber++);
                lineItem.setDescription(
                        extractedLineItem.getDescription()
                );
                lineItem.setQuantity(
                        extractedLineItem.getQuantity()
                );
                lineItem.setUnitPrice(
                        extractedLineItem.getUnitPrice()
                );
                lineItem.setTotal(
                        extractedLineItem.getTotal()
                );

                invoice.addLineItem(lineItem);
            }
        }

        return invoiceRepository.save(invoice);
    }

    private Vendor resolveVendor(
            InvoiceConfirmationDecisionDto decision,
            ExtractedInvoiceDto confirmedInvoice) {

        switch (decision.getVendorAction()) {

            case USE_EXISTING -> {

                Vendor vendor = vendorRepository
                        .findById(decision.getVendorId())
                        .orElseThrow(() ->
                                new EntityNotFoundException(
                                        "Selected vendor not found: "
                                                + decision.getVendorId()
                                )
                        );

                // Prevent associating an invoice with a vendor
                // having a different GSTIN.
                String invoiceGstin = normalizeOptional(
                        confirmedInvoice.getGstin()
                );

                String vendorGstin = normalizeOptional(
                        vendor.getGstin()
                );

                if (invoiceGstin != null
                        && vendorGstin != null
                        && !invoiceGstin.equalsIgnoreCase(vendorGstin)) {

                    throw new IllegalArgumentException(
                            "Selected vendor GSTIN does not match invoice GSTIN"
                    );
                }

                return vendor;
            }

            case CREATE_NEW -> {

                VendorCreateRequestDto details =
                        decision.getVendorDetails();

                if (details == null
                        || details.getRegisteredName() == null
                        || details.getRegisteredName().isBlank()) {

                    throw new IllegalArgumentException(
                            "Registered vendor name is required"
                    );
                }

                String gstin = normalizeOptional(details.getGstin());
                String pan = normalizeOptional(details.getPan());

                // Validate supplied GSTIN.
                if (gstin != null) {

                    if (!GSTIN_PATTERN.matcher(gstin).matches()) {
                        throw new IllegalArgumentException(
                                "Invalid vendor GSTIN format"
                        );
                    }

                    // Prevent creating a vendor with an existing GSTIN.
                    Optional<Vendor> existingVendor =
                            vendorRepository.findVendorByGstinEqualsIgnoreCase(
                                    gstin
                            );

                    if (existingVendor.isPresent()) {
                        throw new IllegalArgumentException(
                                "A vendor with this GSTIN already exists. "
                                        + "Please select the existing vendor."
                        );
                    }
                }

                // Validate supplied PAN.
                if (pan != null && !PAN_PATTERN.matcher(pan).matches()) {
                    throw new IllegalArgumentException(
                            "Invalid vendor PAN format"
                    );
                }

                // If both contain GSTIN, they must agree.
                String invoiceGstin = normalizeOptional(
                        confirmedInvoice.getGstin()
                );

                if (invoiceGstin != null
                        && gstin != null
                        && !invoiceGstin.equalsIgnoreCase(gstin)) {

                    throw new IllegalArgumentException(
                            "New vendor GSTIN does not match invoice GSTIN"
                    );
                }

                Vendor vendor = new Vendor();

                vendor.setRegisteredName(
                        details.getRegisteredName().trim()
                );

                vendor.setGstin(gstin);
                vendor.setPan(pan);

                vendor.setEmail(
                        details.getEmail() != null
                                ? details.getEmail().trim()
                                : null
                );

                vendor.setPhone(
                        details.getPhone() != null
                                ? details.getPhone().trim()
                                : null
                );

                vendor.setAddress(
                        details.getAddress() != null
                                ? details.getAddress().trim()
                                : null
                );

                return vendorRepository.save(vendor);
            }
        }

        throw new IllegalArgumentException(
                "Unsupported vendor resolution action"
        );
    }

    private void validateDecisionIndexes(
            List<InvoiceConfirmationDecisionDto> decisions,
            int extractedInvoiceCount) {

        if (decisions == null || decisions.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one confirmation decision is required"
            );
        }

        Set<Integer> receivedIndexes = new HashSet<>();

        for (InvoiceConfirmationDecisionDto decision : decisions) {

            if (decision == null
                    || decision.getExtractionIndex() == null
                    || decision.getAction() == null) {

                throw new IllegalArgumentException(
                        "Every decision must contain an extraction index and action"
                );
            }

            int index = decision.getExtractionIndex();

            if (index < 0 || index >= extractedInvoiceCount) {
                throw new IllegalArgumentException(
                        "Invalid extraction index: " + index
                );
            }

            if (!receivedIndexes.add(index)) {
                throw new IllegalArgumentException(
                        "Duplicate extraction index: " + index
                );
            }

            switch (decision.getAction()) {

                case SAVE_NEW, SAVE_AS_REVISION -> {

                    if (decision.getInvoice() == null) {
                        throw new IllegalArgumentException(
                                "Invoice details are required for extraction index "
                                        + index
                        );
                    }

                    validateVendorDecision(decision);
                }

                case CONFIRM_DUPLICATE, SKIP -> {

                    if (decision.getInvoice() != null) {
                        throw new IllegalArgumentException(
                                "Invoice details should not be supplied for action "
                                        + decision.getAction()
                        );
                    }

                    if (decision.getVendorAction() != null
                            || decision.getVendorId() != null
                            || decision.getVendorDetails() != null) {

                        throw new IllegalArgumentException(
                                "Vendor details must not be supplied for action "
                                        + decision.getAction()
                        );
                    }
                }
            }
        }

        if (receivedIndexes.size() != extractedInvoiceCount) {
            throw new IllegalArgumentException(
                    "A decision is required for every extracted invoice"
            );
        }
    }

    private void validateTargetInvoiceIsPresent(
            InvoiceConfirmationDecisionDto decision) {

        if (decision.getTargetInvoiceId() == null) {
            throw new IllegalArgumentException(
                    "Target invoice ID is required for "
                            + decision.getAction()
            );
        }
    }

    private void validateTargetInvoiceIsAbsent(
            InvoiceConfirmationDecisionDto decision) {

        if (decision.getTargetInvoiceId() != null) {
            throw new IllegalArgumentException(
                    "Target invoice ID must not be supplied for "
                            + decision.getAction()
            );
        }
    }

    private void validateVendorDecision(
            InvoiceConfirmationDecisionDto decision) {
        log.info("========== VENDOR DECISION DEBUG ==========");
        log.info("Extraction Index: {}", decision.getExtractionIndex());
        log.info("Invoice Action: {}", decision.getAction());
        log.info("Vendor Action: {}", decision.getVendorAction());
        log.info("Vendor ID: {}", decision.getVendorId());
        log.info("Vendor Details: {}", decision.getVendorDetails());
        log.info("===========================================");

        if (decision.getVendorAction() == null) {
            throw new IllegalArgumentException(
                    "Vendor action is required for "
                            + decision.getAction()
            );
        }

        switch (decision.getVendorAction()) {

            case USE_EXISTING -> {

                if (decision.getVendorId() == null) {
                    throw new IllegalArgumentException(
                            "Vendor ID is required when using an existing vendor"
                    );
                }

                if (decision.getVendorDetails() != null) {
                    throw new IllegalArgumentException(
                            "Vendor details must not be supplied when using an existing vendor"
                    );
                }
            }

            case CREATE_NEW -> {

                if (decision.getVendorId() != null) {
                    throw new IllegalArgumentException(
                            "Vendor ID must not be supplied when creating a new vendor"
                    );
                }

                if (decision.getVendorDetails() == null) {
                    throw new IllegalArgumentException(
                            "Vendor details are required when creating a new vendor"
                    );
                }
            }
        }
    }

    private InvoiceConfirmationResultDto buildResult(
            InvoiceConfirmationDecisionDto decision,
            UUID invoiceId,
            UUID targetInvoiceId,
            String invoiceNumber,
            String message) {

        return InvoiceConfirmationResultDto.builder()
                .extractionIndex(decision.getExtractionIndex())
                .action(decision.getAction())
                .invoiceId(invoiceId)
                .targetInvoiceId(targetInvoiceId)
                .invoiceNumber(invoiceNumber)
                .message(message)
                .build();
    }

    private static final Pattern GSTIN_PATTERN = Pattern.compile(
            "^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$"
    );

    private static final Pattern PAN_PATTERN = Pattern.compile(
            "^[A-Z]{5}[0-9]{4}[A-Z]$"
    );

    private String normalizeOptional(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim().toUpperCase(Locale.ROOT);
    }
}