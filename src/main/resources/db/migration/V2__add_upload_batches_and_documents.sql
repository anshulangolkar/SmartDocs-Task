
-- =====================================================
-- V2: UPLOAD BATCHES AND UPLOADED DOCUMENTS
-- =====================================================


-- =====================================================
-- 1. INVOICE UPLOAD BATCHES
-- =====================================================

CREATE TABLE invoice_upload_batches (

                                        id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                        uploaded_by UUID NOT NULL,

                                        total_files INTEGER NOT NULL,

                                        created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                        CONSTRAINT fk_upload_batch_user
                                            FOREIGN KEY (uploaded_by)
                                                REFERENCES users(id)
                                                ON DELETE RESTRICT,

                                        CONSTRAINT chk_upload_batch_total_files
                                            CHECK (total_files > 0)
);


CREATE INDEX idx_upload_batches_uploaded_by
    ON invoice_upload_batches(uploaded_by);

CREATE INDEX idx_upload_batches_created_at
    ON invoice_upload_batches(created_at DESC);


-- =====================================================
-- 2. UPLOADED DOCUMENTS
-- =====================================================

CREATE TABLE uploaded_documents (

                                    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                    batch_id UUID NOT NULL,

                                    original_file_name VARCHAR(255) NOT NULL,

                                    s3_object_key VARCHAR(500) NOT NULL UNIQUE,

                                    content_type VARCHAR(100) NOT NULL,

                                    file_size BIGINT NOT NULL,

                                    file_hash VARCHAR(64),

                                    processing_status VARCHAR(30) NOT NULL DEFAULT 'UPLOADED',

                                    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                    CONSTRAINT fk_document_upload_batch
                                        FOREIGN KEY (batch_id)
                                            REFERENCES invoice_upload_batches(id)
                                            ON DELETE CASCADE,

                                    CONSTRAINT chk_document_file_size
                                        CHECK (file_size > 0),

                                    CONSTRAINT chk_document_processing_status
                                        CHECK (
                                            processing_status IN (
                                                                  'UPLOADED',
                                                                  'PROCESSING',
                                                                  'COMPLETED',
                                                                  'FAILED'
                                                )
                                            )
);


CREATE INDEX idx_uploaded_documents_batch_id
    ON uploaded_documents(batch_id);

CREATE INDEX idx_uploaded_documents_processing_status
    ON uploaded_documents(processing_status);

CREATE INDEX idx_uploaded_documents_file_hash
    ON uploaded_documents(file_hash);


-- =====================================================
-- 3. ADD DOCUMENT RELATIONSHIP TO INVOICES
-- =====================================================

ALTER TABLE invoices
    ADD COLUMN source_document_id UUID,
    ADD COLUMN source_page_start INTEGER,
    ADD COLUMN source_page_end INTEGER;


-- =====================================================
-- 4. MIGRATE EXISTING INVOICE DOCUMENT INFORMATION
-- =====================================================
-- Existing invoices currently contain their own file
-- information. Move that information into the new
-- uploaded_documents table without losing existing data.
--
-- For every existing invoice:
--   - Create one upload batch.
--   - Create one uploaded document.
--   - Link the invoice to that document.


CREATE TEMPORARY TABLE invoice_upload_migration_map (
                                                        invoice_id UUID PRIMARY KEY,
                                                        batch_id UUID NOT NULL,
                                                        document_id UUID NOT NULL
) ON COMMIT DROP;


INSERT INTO invoice_upload_migration_map (
    invoice_id,
    batch_id,
    document_id
)
SELECT
    id,
    gen_random_uuid(),
    gen_random_uuid()
FROM invoices;


-- Create one batch for each existing invoice.

INSERT INTO invoice_upload_batches (
    id,
    uploaded_by,
    total_files,
    created_at
)
SELECT
    m.batch_id,
    i.uploaded_by,
    1,
    i.created_at
FROM invoice_upload_migration_map m
         JOIN invoices i ON i.id = m.invoice_id;


-- Create one document for each existing invoice.

INSERT INTO uploaded_documents (
    id,
    batch_id,
    original_file_name,
    s3_object_key,
    content_type,
    file_size,
    file_hash,
    processing_status,
    created_at
)
SELECT
    m.document_id,
    m.batch_id,
    i.original_file_name,
    i.s3_object_key,
    i.content_type,
    i.file_size,
    i.file_hash,
    i.processing_status,
    i.created_at
FROM invoice_upload_migration_map m
         JOIN invoices i ON i.id = m.invoice_id;


-- Link existing invoices to their new documents.

UPDATE invoices i
SET source_document_id = m.document_id
FROM invoice_upload_migration_map m
WHERE i.id = m.invoice_id;


-- =====================================================
-- 5. ADD FOREIGN KEY AND VALIDATION CONSTRAINTS
-- =====================================================

ALTER TABLE invoices
    ALTER COLUMN source_document_id SET NOT NULL;


ALTER TABLE invoices
    ADD CONSTRAINT fk_invoice_source_document
        FOREIGN KEY (source_document_id)
            REFERENCES uploaded_documents(id)
            ON DELETE RESTRICT;


ALTER TABLE invoices
    ADD CONSTRAINT chk_invoice_source_page_range
        CHECK (
            (source_page_start IS NULL AND source_page_end IS NULL)
                OR
            (
                source_page_start > 0
                    AND source_page_end >= source_page_start
                )
            );


CREATE INDEX idx_invoices_source_document_id
    ON invoices(source_document_id);


-- =====================================================
-- 6. REMOVE OLD DOCUMENT COLUMNS FROM INVOICES
-- =====================================================
-- These fields now belong to uploaded_documents.
-- Their existing values have already been migrated.

ALTER TABLE invoices
    DROP COLUMN original_file_name,
    DROP COLUMN s3_object_key,
    DROP COLUMN content_type,
    DROP COLUMN file_size,
    DROP COLUMN file_hash;
