CREATE SCHEMA IF NOT EXISTS public;

GRANT USAGE, CREATE ON SCHEMA public TO neondb_owner;

ALTER ROLE neondb_owner SET search_path TO public;

CREATE TABLE users (
                       id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                       name VARCHAR(100) NOT NULL,

                       email VARCHAR(255) NOT NULL UNIQUE,

                       password_hash VARCHAR(255) NOT NULL,

                       enabled BOOLEAN NOT NULL DEFAULT TRUE,

                       created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);


-- =========================================
-- 2. VENDORS
-- =========================================

CREATE TABLE vendors (
                         id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                         registered_name VARCHAR(255) NOT NULL,

                         gstin VARCHAR(15),

                         pan VARCHAR(10),

                         email VARCHAR(255),

                         phone VARCHAR(20),

                         address TEXT,

                         created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                         updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                         CONSTRAINT chk_vendor_gstin_not_blank
                             CHECK (gstin IS NULL OR BTRIM(gstin) <> '')
);

-- A GSTIN can belong to only one vendor.
-- Multiple vendors can have NULL GSTIN.
CREATE UNIQUE INDEX uk_vendors_gstin
    ON vendors (gstin)
    WHERE gstin IS NOT NULL;


-- =========================================
-- 3. INVOICES
-- =========================================

CREATE TABLE invoices (
                          id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    -- Vendor relationship
                          vendor_id UUID,

                          vendor_name_on_invoice VARCHAR(255),

                          gstin_on_invoice VARCHAR(15),

    -- User relationships
                          uploaded_by UUID NOT NULL,

                          reviewed_by UUID,

    -- Invoice information
                          invoice_number VARCHAR(100),

                          normalized_invoice_number VARCHAR(100),

                          invoice_date DATE,

                          due_date DATE,

                          currency VARCHAR(3) NOT NULL DEFAULT 'INR',

                          subtotal NUMERIC(15,2),

                          tax_amount NUMERIC(15,2),

                          total_amount NUMERIC(15,2),

    -- Uploaded document information
                          original_file_name VARCHAR(255) NOT NULL,

                          s3_object_key VARCHAR(500) NOT NULL UNIQUE,

                          content_type VARCHAR(100) NOT NULL,

                          file_size BIGINT NOT NULL,

                          file_hash VARCHAR(64),

    -- AI extraction and validation
                          ai_extracted_data JSONB,

                          validation_results JSONB,

                          extraction_model VARCHAR(100),

    -- Processing status
                          processing_status VARCHAR(30) NOT NULL DEFAULT 'UPLOADED',

    -- Human review status
                          review_status VARCHAR(30) NOT NULL DEFAULT 'NEEDS_REVIEW',

    -- Duplicate detection status
                          duplicate_status VARCHAR(30) NOT NULL DEFAULT 'NONE',

                          payment_status VARCHAR(10) NOT NULL DEFAULT 'UNPAID',

    -- Invoice relationships
                          duplicate_of_invoice_id UUID,

                          revised_from_invoice_id UUID,

    -- Timestamps
                          created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                          updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                          extraction_completed_at TIMESTAMPTZ,

                          reviewed_at TIMESTAMPTZ,

    -- Optimistic locking
                          version BIGINT NOT NULL DEFAULT 0,

    -- Foreign keys
                          CONSTRAINT fk_invoice_vendor
                              FOREIGN KEY (vendor_id)
                                  REFERENCES vendors(id)
                                  ON DELETE SET NULL,

                          CONSTRAINT fk_invoice_uploaded_by
                              FOREIGN KEY (uploaded_by)
                                  REFERENCES users(id)
                                  ON DELETE RESTRICT,

                          CONSTRAINT fk_invoice_reviewed_by
                              FOREIGN KEY (reviewed_by)
                                  REFERENCES users(id)
                                  ON DELETE SET NULL,

                          CONSTRAINT fk_invoice_duplicate
                              FOREIGN KEY (duplicate_of_invoice_id)
                                  REFERENCES invoices(id)
                                  ON DELETE SET NULL,

                          CONSTRAINT fk_invoice_revised_from
                              FOREIGN KEY (revised_from_invoice_id)
                                  REFERENCES invoices(id)
                                  ON DELETE SET NULL,

    -- Status validation
                          CONSTRAINT chk_invoice_processing_status
                              CHECK (
                                  processing_status IN (
                                                        'UPLOADED',
                                                        'PROCESSING',
                                                        'COMPLETED',
                                                        'FAILED'
                                      )
                                  ),

                          CONSTRAINT chk_invoice_review_status
                              CHECK (
                                  review_status IN (
                                                    'NEEDS_REVIEW',
                                                    'READY_FOR_REVIEW',
                                                    'REVIEWED',
                                                    'REJECTED'
                                      )
                                  ),

                          CONSTRAINT chk_invoice_duplicate_status
                              CHECK (
                                  duplicate_status IN (
                                                       'NONE',
                                                       'POTENTIAL_DUPLICATE',
                                                       'CONFIRMED_DUPLICATE',
                                                       'DISMISSED'
                                      )
                                  ),

                          CONSTRAINT chk_invoice_currency
                              CHECK (currency ~ '^[A-Z]{3}$'),

                          CONSTRAINT chk_invoice_file_size
                              CHECK (file_size > 0),

                          CONSTRAINT chk_invoice_payment_status
                              CHECK (payment_status IN ('PAID', 'UNPAID'))
);


-- Useful indexes for invoice queries
CREATE INDEX idx_invoices_created_at
    ON invoices (created_at DESC);

CREATE INDEX idx_invoices_vendor_id
    ON invoices (vendor_id);

CREATE INDEX idx_invoices_uploaded_by
    ON invoices (uploaded_by);

CREATE INDEX idx_invoices_processing_status
    ON invoices (processing_status);

CREATE INDEX idx_invoices_review_status
    ON invoices (review_status);

CREATE INDEX idx_invoices_duplicate_status
    ON invoices (duplicate_status);

-- Helps identify possible duplicates.
-- This is deliberately NOT a unique index.
CREATE INDEX idx_invoices_vendor_invoice_number
    ON invoices (vendor_id, normalized_invoice_number);


-- =========================================
-- 4. INVOICE LINE ITEMS
-- =========================================

CREATE TABLE invoice_line_items (
                                    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                    invoice_id UUID NOT NULL,

                                    line_number INTEGER NOT NULL,

                                    description VARCHAR(500),

                                    quantity NUMERIC(15,3),

                                    unit_price NUMERIC(15,2),

                                    total NUMERIC(15,2),

                                    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                    CONSTRAINT fk_line_item_invoice
                                        FOREIGN KEY (invoice_id)
                                            REFERENCES invoices(id)
                                            ON DELETE CASCADE,

                                    CONSTRAINT uk_invoice_line_number
                                        UNIQUE (invoice_id, line_number)
);

CREATE INDEX idx_invoice_line_items_invoice_id
    ON invoice_line_items (invoice_id);
