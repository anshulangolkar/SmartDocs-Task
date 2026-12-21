package com.invoice.invoice_manager.invoice.repository;

import com.invoice.invoice_manager.invoice.entity.InvoiceUploadBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface InvoiceUploadBatchRepository extends JpaRepository<InvoiceUploadBatch, UUID> {
}
