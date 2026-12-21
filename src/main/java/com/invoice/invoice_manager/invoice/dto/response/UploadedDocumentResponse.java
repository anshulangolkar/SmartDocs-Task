package com.invoice.invoice_manager.invoice.dto.response;

import com.invoice.invoice_manager.constants.ProcessingStatus;
import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class UploadedDocumentResponse {

    private UUID documentId;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private ProcessingStatus processingStatus;
}