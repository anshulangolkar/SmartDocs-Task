package com.invoice.invoice_manager.invoice.service;

import com.invoice.invoice_manager.aws.service.S3StorageService;
import com.invoice.invoice_manager.constants.ProcessingStatus;
import com.invoice.invoice_manager.invoice.dto.response.InvoiceUploadResponse;
import com.invoice.invoice_manager.invoice.entity.InvoiceUploadBatch;
import com.invoice.invoice_manager.invoice.entity.UploadedDocument;
import com.invoice.invoice_manager.invoice.repository.InvoiceUploadBatchRepository;
import com.invoice.invoice_manager.invoice.repository.UploadedDocumentRepository;
import com.invoice.invoice_manager.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceUploadService {

    private static final long MAX_FILE_SIZE =
            10 * 1024 * 1024;

    private static final int MAX_FILES = 10;

    private final InvoiceUploadBatchRepository batchRepository;
    private final UploadedDocumentRepository documentRepository;
    private final S3StorageService s3StorageService;
    private final InvoiceProcessingService invoiceProcessingService;

    public InvoiceUploadResponse uploadInvoices(
            List<MultipartFile> files,
            User uploadedBy
    ) {

        // 1. Validate all files before uploading anything.
        validateFiles(files);

        // 2. Create an upload batch.
        InvoiceUploadBatch batch = new InvoiceUploadBatch();

        batch.setUploadedBy(uploadedBy);
        batch.setTotalFiles(files.size());

        batch = batchRepository.save(batch);

        List<UploadedDocument> uploadedDocuments =
                new ArrayList<>();

        List<String> uploadedObjectKeys =
                new ArrayList<>();

        // 3. Upload files and register their metadata.
        try {

            for (MultipartFile file : files) {

                String objectKey = s3StorageService.uploadFile(
                        file.getInputStream(),
                        file.getSize(),
                        file.getContentType(),
                        file.getOriginalFilename()
                );

                uploadedObjectKeys.add(objectKey);

                UploadedDocument document =
                        new UploadedDocument();

                document.setBatch(batch);
                document.setOriginalFileName(
                        file.getOriginalFilename()
                );
                document.setS3ObjectKey(objectKey);
                document.setContentType(file.getContentType());
                document.setFileSize(file.getSize());
                document.setProcessingStatus(
                        ProcessingStatus.UPLOADED
                );

                document = documentRepository.save(document);

                uploadedDocuments.add(document);
            }

        } catch (Exception ex) {

            // 4. Clean up S3 files if registration/upload fails.
            for (String objectKey : uploadedObjectKeys) {

                try {
                    s3StorageService.deleteFile(objectKey);

                } catch (Exception cleanupException) {

                    log.error(
                            "Failed to delete S3 object: {}",
                            objectKey,
                            cleanupException
                    );
                }
            }

            throw new IllegalStateException(
                    "Failed to upload invoice documents",
                    ex
            );
        }

        // 5. Process all uploaded documents.
        // This invokes Gemini extraction and duplicate detection.
        return invoiceProcessingService.processDocuments(
                batch.getId(),
                uploadedDocuments.stream()
                        .map(UploadedDocument::getId)
                        .toList(),
                uploadedBy
        );
    }

    private void validateFiles(List<MultipartFile> files) {

        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one file is required"
            );
        }

        if (files.size() > MAX_FILES) {
            throw new IllegalArgumentException(
                    "Maximum " + MAX_FILES +
                            " files can be uploaded at once"
            );
        }

        for (MultipartFile file : files) {
            validateFile(file);
        }
    }

    private void validateFile(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "Uploaded file cannot be empty"
            );
        }

        String contentType = file.getContentType();

        if (contentType == null ||
                !(contentType.equalsIgnoreCase("application/pdf") ||
                        contentType.equalsIgnoreCase("image/jpeg") ||
                        contentType.equalsIgnoreCase("image/png"))) {

            throw new IllegalArgumentException(
                    "Only PDF, JPEG and PNG files are supported"
            );
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException(
                    "File size cannot exceed 10 MB"
            );
        }

        String filename = file.getOriginalFilename();

        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException(
                    "Original filename is required"
            );
        }
    }
}