package com.invoice.invoice_manager.invoice.service;


import com.invoice.invoice_manager.constants.ProcessingStatus;
import com.invoice.invoice_manager.invoice.entity.InvoiceUploadBatch;
import com.invoice.invoice_manager.invoice.entity.UploadedDocument;
import com.invoice.invoice_manager.invoice.repository.InvoiceUploadBatchRepository;
import com.invoice.invoice_manager.invoice.repository.UploadedDocumentRepository;
import com.invoice.invoice_manager.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InvoiceUploadRegistrationService {

    private final InvoiceUploadBatchRepository batchRepository;
    private final UploadedDocumentRepository documentRepository;

    @Transactional
    public RegisteredBatch registerBatch(
            List<UploadedFileMetadata> uploadedFiles,
            User uploadedBy) {

        InvoiceUploadBatch batch = new InvoiceUploadBatch();

        batch.setUploadedBy(uploadedBy);
        batch.setTotalFiles(uploadedFiles.size());

        batch = batchRepository.save(batch);

        List<UploadedDocument> documents = new ArrayList<>();

        for (UploadedFileMetadata metadata : uploadedFiles) {

            UploadedDocument document = new UploadedDocument();

            document.setBatch(batch);
            document.setOriginalFileName(metadata.fileName());
            document.setS3ObjectKey(metadata.s3ObjectKey());
            document.setContentType(metadata.contentType());
            document.setFileSize(metadata.fileSize());
            document.setProcessingStatus(ProcessingStatus.UPLOADED);

            documents.add(document);
        }

        List<UploadedDocument> savedDocuments =
                documentRepository.saveAllAndFlush(documents);

        List<UUID> documentIds = savedDocuments.stream()
                .map(UploadedDocument::getId)
                .toList();

        return new RegisteredBatch(batch.getId(), documentIds);
    }

    public record UploadedFileMetadata(
            String fileName,
            String s3ObjectKey,
            String contentType,
            Long fileSize
    ) {
    }

    public record RegisteredBatch(
            UUID batchId,
            List<UUID> documentIds
    ) {
    }
}
