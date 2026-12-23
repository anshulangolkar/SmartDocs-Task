ALTER TABLE invoices
    ADD COLUMN extraction_index INTEGER;

ALTER TABLE invoices
    ADD CONSTRAINT uk_invoice_document_extraction_index
        UNIQUE (source_document_id, extraction_index);