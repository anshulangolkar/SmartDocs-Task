ALTER TABLE uploaded_documents
    ADD COLUMN extraction_data JSONB;

ALTER TABLE invoices
    ADD COLUMN payment_date date;