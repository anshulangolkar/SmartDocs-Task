package com.invoice.invoice_manager.invoice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.invoice.invoice_manager.aws.service.S3StorageService;
import com.invoice.invoice_manager.constants.ProcessingStatus;

import com.invoice.invoice_manager.exception.AccessDeniedException;
import com.invoice.invoice_manager.gemini.service.GeminiInvoiceExtractionService;
import com.invoice.invoice_manager.invoice.dto.extraction.ExtractedInvoiceDto;
import com.invoice.invoice_manager.invoice.dto.processing.response.*;
import com.invoice.invoice_manager.invoice.dto.extraction.InvoiceExtractionResponseDto;
import com.invoice.invoice_manager.invoice.dto.response.InvoiceUploadResponse;
import com.invoice.invoice_manager.invoice.dto.validation.InvoiceDocumentValidationDto;
import com.invoice.invoice_manager.invoice.dto.validation.InvoiceValidationResultDto;
import com.invoice.invoice_manager.invoice.entity.Invoice;
import com.invoice.invoice_manager.invoice.entity.UploadedDocument;
import com.invoice.invoice_manager.invoice.repository.InvoiceRepository;
import com.invoice.invoice_manager.invoice.repository.UploadedDocumentRepository;

import com.invoice.invoice_manager.user.entity.User;

import com.invoice.invoice_manager.vendor.dto.VendorMatchDto;
import com.invoice.invoice_manager.vendor.service.VendorMatchingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;


@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceProcessingService {

    private final UploadedDocumentRepository uploadedDocumentRepository;
    private final S3StorageService s3StorageService;
    private final GeminiInvoiceExtractionService geminiInvoiceExtractionService;
    private final InvoiceDuplicateDetectionService duplicateDetectionService;
    private final ObjectMapper objectMapper;
    private final InvoiceValidationService invoiceValidationService;
    private final VendorMatchingService vendorMatchingService;

    // Keep your existing dependencies required by confirmInvoices()
    // and its helper methods.

    public InvoiceUploadResponse processDocuments(
            UUID batchId,
            List<UUID> documentIds,
            User currentUser) {

        List<InvoiceProcessingResponseDto> documentResponses =
                new ArrayList<>();

        int totalInvoicesExtracted = 0;

        for (UUID documentId : documentIds) {

            // processDocument handles its own exception and returns FAILED.
            // Therefore, one failure does not stop the remaining documents.
            InvoiceProcessingResponseDto response =
                    processDocument(documentId, currentUser);

            documentResponses.add(response);

            totalInvoicesExtracted +=
                    response.getTotalInvoicesExtracted();
        }

        return InvoiceUploadResponse.builder()
                .batchId(batchId)
                .message("Invoice documents processed")
                .totalFiles(documentIds.size())
                .totalInvoicesExtracted(totalInvoicesExtracted)
                .documents(documentResponses)
                .build();
    }

    public InvoiceProcessingResponseDto processDocument(
            UUID documentId,
            User currentUser) {

        UploadedDocument document = null;
        Path tempFile = null;

        boolean processingStarted = false;

        try {

            // 1. Load document with batch and uploader.
            document = uploadedDocumentRepository
                    .findByIdWithBatchAndUploader(documentId)
                    .orElseThrow(() ->
                            new IllegalArgumentException(
                                    "Uploaded document not found: " + documentId
                            )
                    );

            // 2. Validate ownership.
            validateOwnership(document, currentUser);

            // 3. Validate processing status.
            ProcessingStatus currentStatus =
                    document.getProcessingStatus();

            if (currentStatus != ProcessingStatus.UPLOADED &&
                    currentStatus != ProcessingStatus.FAILED) {

                throw new IllegalStateException(
                        "Document cannot be processed. Current status: "
                                + currentStatus
                );
            }

            // 4. Mark document as PROCESSING.
            document.setProcessingStatus(ProcessingStatus.PROCESSING);
            uploadedDocumentRepository.saveAndFlush(document);

            processingStarted = true;

            InvoiceExtractionResponseDto extractionResponse;

            // 5. Reuse extraction JSON if it was already saved.
            if (document.getExtractionData() != null) {

                log.info(
                        "Reusing saved extraction data for document {}",
                        documentId
                );

                extractionResponse = objectMapper.treeToValue(
                        document.getExtractionData(),
                        InvoiceExtractionResponseDto.class
                );

            } else {

                // 6. Download original document from S3.
                byte[] fileBytes =
                        s3StorageService.downloadFile(
                                document.getS3ObjectKey()
                        );

                if (fileBytes == null || fileBytes.length == 0) {
                    throw new IllegalStateException(
                            "Downloaded document is empty"
                    );
                }

                // 7. Create temporary file with the original extension.
                String extension = getFileExtension(
                        document.getOriginalFileName()
                );

                tempFile = Files.createTempFile(
                        "invoice-",
                        extension
                );

                Files.write(tempFile, fileBytes);

                // 8. Extract invoices using Gemini.
                extractionResponse =
                        geminiInvoiceExtractionService.extractInvoices(
                                tempFile,
                                document.getContentType()
                        );

                if (extractionResponse == null ||
                        extractionResponse.getInvoices() == null) {

                    throw new IllegalStateException(
                            "Gemini returned an invalid extraction response"
                    );
                }

                // 9. Persist original Gemini extraction JSON.
                document.setExtractionData(
                        objectMapper.valueToTree(extractionResponse)
                );

                uploadedDocumentRepository.saveAndFlush(document);
            }

            // 10. Handle a valid response containing no invoices.
            if (extractionResponse.getInvoices().isEmpty()) {

                InvoiceDocumentValidationDto emptyValidation =
                        InvoiceDocumentValidationDto.builder()
                                .totalInvoicesValidated(0)
                                .totalErrors(0)
                                .totalWarnings(0)
                                .invoiceResults(List.of())
                                .build();

                document.setValidationResults(
                        objectMapper.valueToTree(emptyValidation)
                );

                document.setProcessingStatus(
                        ProcessingStatus.COMPLETED
                );

                uploadedDocumentRepository.saveAndFlush(document);

                return buildProcessingResponse(
                        document,
                        "Processing completed. No invoices were detected.",
                        List.of()
                );
            }

            // 11. Run duplicate detection for every extracted invoice.
            List<InvoiceReviewDto> invoiceReviews =
                    new ArrayList<>();

            List<InvoiceValidationResultDto> validationResults =
                    new ArrayList<>();

            List<ExtractedInvoiceDto> extractedInvoices =
                    extractionResponse.getInvoices();

            for (int index = 0;
                 index < extractedInvoices.size();
                 index++) {

                ExtractedInvoiceDto extractedInvoice =
                        extractedInvoices.get(index);

                // A. Duplicate detection
                List<ExistingInvoiceSummaryDto> existingInvoices =
                        duplicateDetectionService.findPotentialDuplicates(
                                document.getId(),
                                extractedInvoice
                        );

                boolean potentialDuplicate = !existingInvoices.isEmpty();

                // B. Invoice validation
                InvoiceValidationResultDto validationResult =
                        invoiceValidationService.validate(
                                extractedInvoice,
                                potentialDuplicate
                        );

                validationResults.add(validationResult);

                // C. Vendor matching
                VendorMatchDto vendorMatch =
                        vendorMatchingService.findVendorMatch(
                                extractedInvoice.getVendorName(),
                                extractedInvoice.getGstin()
                        );

                // D. Build combined review response
                invoiceReviews.add(
                        InvoiceReviewDto.builder()
                                .extractionIndex(index)
                                .newInvoice(extractedInvoice)
                                .potentialDuplicate(potentialDuplicate)
                                .existingInvoices(existingInvoices)
                                .reviewStatus(validationResult.getReviewStatus())
                                .validationResult(validationResult)
                                .vendorMatch(vendorMatch)
                                .build()
                );
            }

// 12. Calculate document-level validation summary.
            InvoiceDocumentValidationDto documentValidation =
                    buildDocumentValidation(validationResults);

// 13. Store validation results separately from original extraction.
            document.setValidationResults(
                    objectMapper.valueToTree(documentValidation)
            );

            uploadedDocumentRepository.saveAndFlush(document);

// 14. Mark document as awaiting accountant confirmation.
            document.setProcessingStatus(
                    ProcessingStatus.AWAITING_CONFIRMATION
            );

            uploadedDocumentRepository.saveAndFlush(document);

            return buildProcessingResponse(
                    document,
                    "Invoice extraction and validation completed. "
                            + "Accountant confirmation is required.",
                    invoiceReviews
            );

        } catch (Exception exception) {

            log.error(
                    "Failed to process uploaded document: {}",
                    documentId,
                    exception
            );

            // Keep the original S3 file and any extraction JSON already saved.
            if (document != null && processingStarted) {
                try {
                    document.setProcessingStatus(ProcessingStatus.FAILED);
                    uploadedDocumentRepository.saveAndFlush(document);
                } catch (Exception statusException) {
                    log.error(
                            "Could not update failed status for document {}",
                            documentId,
                            statusException
                    );
                }
            }

            return InvoiceProcessingResponseDto.builder()
                    .documentId(documentId)
                    .fileName(
                            document != null
                                    ? document.getOriginalFileName()
                                    : null
                    )
                    .processingStatus(ProcessingStatus.FAILED)
                    .message(exception.getMessage() != null
                            ? exception.getMessage()
                            : "Document processing failed")
                    .totalInvoicesExtracted(0)
                    .invoices(List.of())
                    .build();

        } finally {

            // Only delete the local temporary file.
            // Never delete the original S3 object here.
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException exception) {
                    log.warn(
                            "Could not delete temporary file: {}",
                            tempFile,
                            exception
                    );
                }
            }
        }
    }

    private void validateOwnership(
            UploadedDocument document,
            User currentUser) {

        UUID documentOwnerId =
                document.getBatch().getUploadedBy().getId();

        if (!documentOwnerId.equals(currentUser.getId())) {
            throw new AccessDeniedException(
                    "You are not authorized to process this document"
            );
        }
    }

    private InvoiceProcessingResponseDto buildProcessingResponse(
            UploadedDocument document,
            String message,
            List<InvoiceReviewDto> invoices) {

        return InvoiceProcessingResponseDto.builder()
                .documentId(document.getId())
                .fileName(document.getOriginalFileName())
                .processingStatus(document.getProcessingStatus())
                .message(message)
                .totalInvoicesExtracted(invoices.size())
                .invoices(invoices)
                .build();
    }

    private String getFileExtension(String fileName) {

        if (fileName == null || !fileName.contains(".")) {
            return ".tmp";
        }

        return fileName.substring(
                fileName.lastIndexOf(".")
        );
    }


    private InvoiceDocumentValidationDto buildDocumentValidation(
            List<InvoiceValidationResultDto> validationResults) {

        int totalErrors = validationResults.stream()
                .mapToInt(InvoiceValidationResultDto::getErrorCount)
                .sum();

        int totalWarnings = validationResults.stream()
                .mapToInt(InvoiceValidationResultDto::getWarningCount)
                .sum();

        return InvoiceDocumentValidationDto.builder()
                .totalInvoicesValidated(validationResults.size())
                .totalErrors(totalErrors)
                .totalWarnings(totalWarnings)
                .invoiceResults(validationResults)
                .build();
    }

}

