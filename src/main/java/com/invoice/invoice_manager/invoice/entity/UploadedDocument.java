package com.invoice.invoice_manager.invoice.entity;

import com.fasterxml.jackson.databind.JsonNode;
import com.invoice.invoice_manager.constants.ProcessingStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;


@Entity
@Table(name = "uploaded_documents")
@Getter
@Setter
@NoArgsConstructor
public class UploadedDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private InvoiceUploadBatch batch;

    @Column(name = "original_file_name", nullable = false)
    private String originalFileName;

    @Column(name = "s3_object_key", nullable = false, unique = true)
    private String s3ObjectKey;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "file_hash")
    private String fileHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable =  false)
    private ProcessingStatus processingStatus = ProcessingStatus.UPLOADED;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "extraction_data", columnDefinition = "jsonb")
    private JsonNode extractionData;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_results", columnDefinition = "jsonb")
    private JsonNode validationResults;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "confirmation_results", columnDefinition = "jsonb")
    private JsonNode confirmationResults;


}
