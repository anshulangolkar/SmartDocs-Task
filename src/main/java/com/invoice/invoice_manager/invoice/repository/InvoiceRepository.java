package com.invoice.invoice_manager.invoice.repository;

import com.invoice.invoice_manager.invoice.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {


    @Query("""
            SELECT i
            FROM Invoice i
            WHERE i.normalizedInvoiceNumber = :invoiceNumber
              AND i.gstinOnInvoice IS NOT NULL
              AND LOWER(i.gstinOnInvoice) = LOWER(:gstin)
            """)
    List<Invoice> findByGstinAndInvoiceNumber(
            @Param("gstin") String gstin,
            @Param("invoiceNumber") String invoiceNumber
    );

    @Query("""
            SELECT i
            FROM Invoice i
            WHERE i.normalizedInvoiceNumber = :invoiceNumber
              AND i.gstinOnInvoice IS NULL
              AND LOWER(TRIM(i.vendorNameOnInvoice)) =
                  LOWER(TRIM(:vendorName))
            """)
    List<Invoice> findByVendorNameAndInvoiceNumber(
            @Param("vendorName") String vendorName,
            @Param("invoiceNumber") String invoiceNumber
    );

    List<Invoice> findByNormalizedInvoiceNumber(String invoiceNumber);

    List<Invoice> findBySourceDocumentId(UUID documentId);




}
