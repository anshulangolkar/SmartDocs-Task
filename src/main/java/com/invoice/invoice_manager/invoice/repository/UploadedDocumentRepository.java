package com.invoice.invoice_manager.invoice.repository;

import com.invoice.invoice_manager.invoice.entity.UploadedDocument;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;


@Repository
public interface UploadedDocumentRepository
        extends JpaRepository<UploadedDocument, UUID> {

    @Query("""
        SELECT d
        FROM UploadedDocument d
        JOIN FETCH d.batch b
        JOIN FETCH b.uploadedBy u
        WHERE d.id = :documentId
        """)
    Optional<UploadedDocument> findByIdWithBatchAndUploader(
            @Param("documentId") UUID documentId
    );

    @Query(value = """
        SELECT DISTINCT d.*
        FROM uploaded_documents d
        CROSS JOIN LATERAL
            jsonb_array_elements(d.extraction_data -> 'invoices')
            AS extracted
        WHERE d.id <> :currentDocumentId
          AND d.extraction_data IS NOT NULL
          AND d.processing_status IN (
              'AWAITING_CONFIRMATION',
              'FAILED'
          )
          AND regexp_replace(
                UPPER(COALESCE(extracted ->> 'invoiceNumber', '')),
                '[[:space:]]+',
                '',
                'g'
              ) = :normalizedInvoiceNumber
        """, nativeQuery = true)
    List<UploadedDocument> findDocumentsWithMatchingInvoiceNumber(
            @Param("currentDocumentId") UUID currentDocumentId,
            @Param("normalizedInvoiceNumber") String normalizedInvoiceNumber
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT d
    FROM UploadedDocument d
    JOIN FETCH d.batch b
    JOIN FETCH b.uploadedBy u
    WHERE d.id = :documentId
    """)
    Optional<UploadedDocument> findByIdWithBatchAndUploaderForUpdate(
            @Param("documentId") UUID documentId
    );
}

