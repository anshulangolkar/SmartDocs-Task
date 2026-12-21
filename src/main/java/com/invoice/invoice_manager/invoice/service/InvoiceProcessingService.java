package com.invoice.invoice_manager.invoice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.invoice.invoice_manager.aws.service.S3StorageService;
import com.invoice.invoice_manager.constants.ProcessingStatus;

import com.invoice.invoice_manager.gemini.service.GeminiInvoiceExtractionService;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.invoice.dto.processing.response.*;
import com.invoice.invoice_manager.invoice.dto.extraction.InvoiceExtractionResponseDto;
import com.invoice.invoice_manager.invoice.dto.response.InvoiceUploadResponse;
import com.invoice.invoice_manager.invoice.entity.Invoice;
import com.invoice.invoice_manager.invoice.entity.UploadedDocument;
import com.invoice.invoice_manager.invoice.repository.InvoiceRepository;
import com.invoice.invoice_manager.invoice.repository.UploadedDocumentRepository;

import com.invoice.invoice_manager.user.entity.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceProcessingService {

    private final UploadedDocumentRepository documentRepository;
    private final S3StorageService s3StorageService;
    private final GeminiInvoiceExtractionService geminiService;
    private final InvoiceDuplicateDetectionService duplicateDetectionService;
    private final ObjectMapper objectMapper;
    private final InvoicePersistenceService persistenceService;
    private final InvoiceRepository invoiceRepository;


    public InvoiceProcessingResponseDto processDocument(
            UUID documentId,
            User currentUser
    ) {

        UploadedDocument document =
                documentRepository.findById(documentId)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Uploaded document not found"
                                )
                        );

        validateOwnership(document, currentUser);

        if (document.getProcessingStatus() != ProcessingStatus.UPLOADED) {
            throw new IllegalStateException(
                    "Document cannot be processed in its current status"
            );
        }

        // Mark document as processing.
        document.setProcessingStatus(ProcessingStatus.PROCESSING);
        documentRepository.saveAndFlush(document);

        Path tempFile = null;

        try {

            // 1. Download original document from S3.
            byte[] fileBytes =
                    s3StorageService.downloadFile(
                            document.getS3ObjectKey()
                    );

            if (fileBytes == null || fileBytes.length == 0) {
                throw new IllegalStateException(
                        "Downloaded document is empty"
                );
            }

            // 2. Create temporary local file.
            String extension = getExtension(
                    document.getOriginalFileName()
            );

            tempFile = Files.createTempFile(
                    "invoice-",
                    extension
            );

            Files.write(tempFile, fileBytes);

            // 3. Extract invoice details using Gemini.
            InvoiceExtractionResponseDto extraction =
                    geminiService.extractInvoices(
                            tempFile,
                            document.getContentType()
                    );

            if (extraction == null ||
                    extraction.getInvoices() == null ||
                    extraction.getInvoices().isEmpty()) {

                throw new IllegalStateException(
                        "No invoices could be extracted from the document"
                );
            }

            // 4. Save extraction response as JSONB.
            document.setExtractionData(
                    objectMapper.valueToTree(extraction)
            );

            documentRepository.saveAndFlush(document);

            // 5. Check for potential duplicates.
            List<InvoiceReviewDto> reviewResults =
                    new ArrayList<>();

            List<ExtractedInvoiceDto> extractedInvoices =
                    extraction.getInvoices();

            for (int i = 0; i < extractedInvoices.size(); i++) {

                ExtractedInvoiceDto extracted =
                        extractedInvoices.get(i);

                List<ExistingInvoiceSummaryDto> candidates =
                        duplicateDetectionService
                                .findPotentialDuplicates(extracted);

                reviewResults.add(
                        InvoiceReviewDto.builder()
                                .extractionIndex(i)
                                .newInvoice(extracted)
                                .potentialDuplicate(!candidates.isEmpty())
                                .existingInvoices(candidates)
                                .build()
                );
            }

            // 6. Mark processing as completed.
            // The accountant still needs to confirm the extracted invoices.
            document.setProcessingStatus(
                    ProcessingStatus.AWAITING_CONFIRMATION
            );

            documentRepository.save(document);

            // 7. Return extraction and duplicate information.
            return InvoiceProcessingResponseDto.builder()
                    .documentId(document.getId())
                    .message(
                            "Invoice extraction completed. " +
                                    "User confirmation required."
                    )
                    .totalInvoicesExtracted(extractedInvoices.size())
                    .invoices(reviewResults)
                    .build();

        } catch (Exception exception) {

            document.setProcessingStatus(ProcessingStatus.FAILED);
            documentRepository.save(document);

            log.error(
                    "Invoice processing failed for document {}",
                    documentId,
                    exception
            );

            throw new IllegalStateException(
                    "Failed to process uploaded invoice document",
                    exception
            );

        } finally {

            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (Exception cleanupException) {
                    log.warn(
                            "Could not delete temporary invoice file",
                            cleanupException
                    );
                }
            }
        }
    }

    public InvoiceUploadResponse processDocuments(
            UUID batchId,
            List<UUID> documentIds,
            User currentUser
    ) {

        List<InvoiceProcessingResponseDto> processingResponses =
                new ArrayList<>();

        for (UUID documentId : documentIds) {

            InvoiceProcessingResponseDto response =
                    processDocument(documentId, currentUser);

            processingResponses.add(response);
        }

        // Build the combined response for the complete upload batch.
        return InvoiceUploadResponse.builder()
                .batchId(batchId)
                .message("Files uploaded and processed successfully")
                .totalFiles(documentIds.size())
                .documents(processingResponses)
                .totalInvoicesExtracted(
                        processingResponses.stream()
                                .mapToInt(
                                        InvoiceProcessingResponseDto::getTotalInvoicesExtracted
                                )
                                .sum()
                )
                .build();
    }




    @Transactional
    public InvoiceConfirmationResponseDto confirmInvoices(
            UUID documentId,
            InvoiceConfirmationRequestDto request,
            User currentUser) {

        UploadedDocument document =
                documentRepository.findById(documentId)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Uploaded document not found"
                                )
                        );

        validateOwnership(document, currentUser);

        if (document.getProcessingStatus()
                != ProcessingStatus.AWAITING_CONFIRMATION) {

            throw new IllegalStateException(
                    "Document is not awaiting confirmation"
            );
        }

        if (document.getExtractionData() == null) {
            throw new IllegalStateException(
                    "Invoice extraction data not found"
            );
        }

        try {

            // 1. Retrieve the original Gemini extraction result
            InvoiceExtractionResponseDto extraction =
                    objectMapper.treeToValue(
                            document.getExtractionData(),
                            InvoiceExtractionResponseDto.class
                    );

            List<ExtractedInvoiceDto> extractedInvoices =
                    extraction.getInvoices();

            List<InvoiceDecisionDto> decisions =
                    request.getDecisions();

            if (decisions == null ||
                    decisions.size() != extractedInvoices.size()) {

                throw new IllegalArgumentException(
                        "A decision is required for every extracted invoice"
                );
            }

            // 2. Validate indices and prevent duplicate decisions
            boolean[] processed =
                    new boolean[extractedInvoices.size()];

            for (InvoiceDecisionDto decision : decisions) {

                Integer index = decision.getExtractionIndex();

                if (index == null ||
                        index < 0 ||
                        index >= extractedInvoices.size()) {

                    throw new IllegalArgumentException(
                            "Invalid extraction index"
                    );
                }

                if (processed[index]) {
                    throw new IllegalArgumentException(
                            "Duplicate decision for extraction index: " + index
                    );
                }

                if (decision.getDecision() == null) {
                    throw new IllegalArgumentException(
                            "Decision is required for extraction index: " + index
                    );
                }

                processed[index] = true;
            }

            // 3. Process each accountant decision
            List<UUID> savedInvoiceIds = new ArrayList<>();

            int duplicateCount = 0;
            int skippedCount = 0;

            for (InvoiceDecisionDto decision : decisions) {

                ExtractedInvoiceDto extracted =
                        extractedInvoices.get(
                                decision.getExtractionIndex()
                        );

                switch (decision.getDecision()) {

                    case SAVE_NEW -> {

                        // Recheck because another accountant might have
                        // saved a matching invoice after extraction.
                        List<ExistingInvoiceSummaryDto> candidates =
                                duplicateDetectionService
                                        .findPotentialDuplicates(extracted);

                        boolean hasCandidate = !candidates.isEmpty();

                        Invoice saved =
                                persistenceService.persistInvoice(
                                        extracted,
                                        document,
                                        currentUser,
                                        null,
                                        hasCandidate
                                );

                        savedInvoiceIds.add(saved.getId());
                    }

                    case SAVE_AS_REVISION -> {

                        Invoice oldInvoice =
                                getVerifiedCandidate(
                                        extracted,
                                        decision.getExistingInvoiceId()
                                );

                        Invoice saved =
                                persistenceService.persistInvoice(
                                        extracted,
                                        document,
                                        currentUser,
                                        oldInvoice,
                                        true
                                );

                        savedInvoiceIds.add(saved.getId());
                    }

                    case CONFIRM_DUPLICATE -> {

                        // Verify that the selected old invoice is still
                        // a valid matching candidate.
                        getVerifiedCandidate(
                                extracted,
                                decision.getExistingInvoiceId()
                        );

                        duplicateCount++;
                    }

                    case SKIP -> skippedCount++;
                }
            }

            // 4. Mark document processing as complete
            document.setProcessingStatus(ProcessingStatus.COMPLETED);

            documentRepository.save(document);

            return InvoiceConfirmationResponseDto.builder()
                    .documentId(document.getId())
                    .message("Invoice confirmation processed successfully")
                    .savedInvoiceIds(savedInvoiceIds)
                    .confirmedDuplicateCount(duplicateCount)
                    .skippedCount(skippedCount)
                    .build();

        } catch (JsonProcessingException exception) {

            throw new IllegalStateException(
                    "Failed to read stored invoice extraction data",
                    exception
            );
        }
    }

    private void validateOwnership(
            UploadedDocument document,
            User currentUser) {

        UUID ownerId =
                document.getBatch().getUploadedBy().getId();

        if (!ownerId.equals(currentUser.getId())) {
            throw new SecurityException(
                    "You are not authorized to process this document"
            );
        }
    }

    private String getExtension(String fileName) {

        int index = fileName.lastIndexOf('.');

        if (index < 0) {
            return ".tmp";
        }

        return fileName.substring(index);
    }

    private Invoice getVerifiedCandidate(
            ExtractedInvoiceDto extracted,
            UUID existingInvoiceId) {

        if (existingInvoiceId == null) {
            throw new IllegalArgumentException(
                    "Existing invoice ID is required"
            );
        }

        boolean isValidCandidate =
                duplicateDetectionService
                        .findPotentialDuplicates(extracted)
                        .stream()
                        .anyMatch(candidate ->
                                candidate.getInvoiceId()
                                        .equals(existingInvoiceId)
                        );

        if (!isValidCandidate) {
            throw new IllegalArgumentException(
                    "Selected invoice is not a valid duplicate candidate"
            );
        }

        return invoiceRepository.findById(existingInvoiceId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Existing invoice not found"
                        )
                );
    }
}
