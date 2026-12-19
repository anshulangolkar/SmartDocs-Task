package com.invoice.invoice_manager.invoice.entity;

import com.invoice.invoice_manager.constants.*;
import com.invoice.invoice_manager.user.entity.User;
import com.invoice.invoice_manager.vendor.entity.Vendor;
import jakarta.persistence.*;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

@Entity
@Table(name = "invoices")
@Getter
@Setter
@NoArgsConstructor
public class Invoice {

    // =========================================
    // PRIMARY KEY
    // =========================================

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;


    // =========================================
    // VENDOR INFORMATION
    // =========================================

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id")
    private Vendor vendor;

    @Column(name = "vendor_name_on_invoice", length = 255)
    private String vendorNameOnInvoice;

    @Column(name = "gstin_on_invoice", length = 15)
    private String gstinOnInvoice;


    // =========================================
    // USER INFORMATION
    // =========================================

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by", nullable = false)
    private User uploadedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private User reviewedBy;


    // =========================================
    // INVOICE DETAILS
    // =========================================

    @Column(name = "invoice_number", length = 100)
    private String invoiceNumber;

    @Column(name = "normalized_invoice_number", length = 100)
    private String normalizedInvoiceNumber;

    @Column(name = "invoice_date")
    private LocalDate invoiceDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "subtotal", precision = 15, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "tax_amount", precision = 15, scale = 2)
    private BigDecimal taxAmount;

    @Column(name = "total_amount", precision = 15, scale = 2)
    private BigDecimal totalAmount;


    // =========================================
    // UPLOADED DOCUMENT INFORMATION
    // =========================================

    @Column(name = "original_file_name", nullable = false, length = 255)
    private String originalFileName;

    @Column(name = "s3_object_key", nullable = false, unique = true, length = 500)
    private String s3ObjectKey;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "file_hash", length = 64)
    private String fileHash;


    // =========================================
    // AI EXTRACTION AND VALIDATION
    // =========================================

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_extracted_data", columnDefinition = "jsonb")
    private JsonNode aiExtractedData;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_results", columnDefinition = "jsonb")
    private JsonNode validationResults;

    @Column(name = "extraction_model", length = 100)
    private String extractionModel;


    // =========================================
    // STATUS INFORMATION
    // =========================================

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false, length = 30)
    private ProcessingStatus processingStatus = ProcessingStatus.UPLOADED;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 30)
    private ReviewStatus reviewStatus = ReviewStatus.NEEDS_REVIEW;

    @Enumerated(EnumType.STRING)
    @Column(name = "duplicate_status", nullable = false, length = 30)
    private DuplicateStatus duplicateStatus = DuplicateStatus.NONE;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 10)
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;


    // =========================================
    // PAYMENT INFORMATION
    // =========================================

    @Column(name = "payment_date")
    private LocalDate paymentDate;


    // =========================================
    // DUPLICATE AND REVISION RELATIONSHIPS
    // =========================================

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "duplicate_of_invoice_id")
    private Invoice duplicateOfInvoice;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revised_from_invoice_id")
    private Invoice revisedFromInvoice;


    // =========================================
    // INVOICE LINE ITEMS
    // =========================================

    @OneToMany(
            mappedBy = "invoice",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("lineNumber ASC")
    private List<InvoiceLineItem> lineItems = new ArrayList<>();


    // =========================================
    // TIMESTAMPS
    // =========================================

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "extraction_completed_at")
    private Instant extractionCompletedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;


    // =========================================
    // OPTIMISTIC LOCKING
    // =========================================

    @Version
    @Column(name = "version", nullable = false)
    private Long version;


    // =========================================
    // HELPER METHODS
    // =========================================

    public void addLineItem(InvoiceLineItem lineItem) {
        lineItems.add(lineItem);
        lineItem.setInvoice(this);
    }

    public void removeLineItem(InvoiceLineItem lineItem) {
        lineItems.remove(lineItem);
        lineItem.setInvoice(null);
    }
}