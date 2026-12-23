package com.invoice.invoice_manager.invoice.service;

import com.invoice.invoice_manager.aws.service.S3StorageService;
import com.invoice.invoice_manager.invoice.dto.response.InvoiceUploadResponse;
import com.invoice.invoice_manager.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;


@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceUploadService {

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;
    private static final int MAX_FILES = 10;

    private static final Set<String> ALLOWED_CONTENT_TYPES =
            Set.of(
                    MediaType.APPLICATION_PDF_VALUE,
                    MediaType.IMAGE_JPEG_VALUE,
                    MediaType.IMAGE_PNG_VALUE
            );

    private final S3StorageService s3StorageService;
    private final InvoiceUploadRegistrationService registrationService;
    private final InvoiceProcessingService invoiceProcessingService;

    public InvoiceUploadResponse uploadInvoices(
            List<MultipartFile> files,
            User uploadedBy) {

        // 1. Validate the complete request first.
        validateFiles(files);

        List<String> uploadedS3Keys = new ArrayList<>();

        List<InvoiceUploadRegistrationService.UploadedFileMetadata>
                uploadedFiles = new ArrayList<>();

        InvoiceUploadRegistrationService.RegisteredBatch registeredBatch;

        try {

            // 2. Upload all files to S3.
            for (MultipartFile file : files) {

                String fileName = file.getOriginalFilename();

                String contentType = file.getContentType();

                String s3ObjectKey = s3StorageService.uploadFile(
                        file.getInputStream(),
                        file.getSize(),
                        contentType,
                        fileName
                );

                uploadedS3Keys.add(s3ObjectKey);

                uploadedFiles.add(
                        new InvoiceUploadRegistrationService.UploadedFileMetadata(
                                fileName,
                                s3ObjectKey,
                                contentType,
                                file.getSize()
                        )
                );
            }

            // 3. Register batch and documents in the database.
            // This call commits its own transaction before returning.
            registeredBatch = registrationService.registerBatch(
                    uploadedFiles,
                    uploadedBy
            );

        } catch (Exception exception) {

            // S3 upload or DB registration failed.
            // No processing has started, so clean up uploaded S3 objects.
            cleanupUploadedFiles(uploadedS3Keys);

            throw new IllegalStateException(
                    "Could not upload and register invoice documents",
                    exception
            );
        }

        // 4. Process documents only after successful registration.
        // Processing failures are returned per document.
        // They do not delete the original S3 files.
        return invoiceProcessingService.processDocuments(
                registeredBatch.batchId(),
                registeredBatch.documentIds(),
                uploadedBy
        );
    }

    private void validateFiles(List<MultipartFile> files) {

        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one invoice file must be provided"
            );
        }

        if (files.size() > MAX_FILES) {
            throw new IllegalArgumentException(
                    "Maximum " + MAX_FILES + " files can be uploaded at once"
            );
        }

        for (MultipartFile file : files) {

            if (file == null || file.isEmpty()) {
                throw new IllegalArgumentException(
                        "Uploaded file cannot be empty"
                );
            }

            if (file.getSize() > MAX_FILE_SIZE) {
                throw new IllegalArgumentException(
                        "File size cannot exceed 10 MB: "
                                + file.getOriginalFilename()
                );
            }

            String contentType = file.getContentType();

            if (contentType == null ||
                    !ALLOWED_CONTENT_TYPES.contains(contentType)) {

                throw new IllegalArgumentException(
                        "Unsupported file type: "
                                + file.getOriginalFilename()
                                + ". Only PDF, JPEG and PNG are supported."
                );
            }

            String fileName = file.getOriginalFilename();

            if (fileName == null || fileName.isBlank()) {
                throw new IllegalArgumentException(
                        "Original file name is required"
                );
            }
        }
    }

    private void cleanupUploadedFiles(List<String> uploadedS3Keys) {

        for (String s3ObjectKey : uploadedS3Keys) {

            try {
                s3StorageService.deleteFile(s3ObjectKey);

            } catch (Exception exception) {

                log.error(
                        "Failed to clean up S3 object: {}",
                        s3ObjectKey,
                        exception
                );
            }
        }
    }
}
